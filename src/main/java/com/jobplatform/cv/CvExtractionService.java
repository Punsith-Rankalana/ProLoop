package com.jobplatform.cv;

import com.jobplatform.ai.AiUsageTracker;
import com.jobplatform.ai.CvStructuredExtractor;
import com.jobplatform.model.CvContent;
import com.jobplatform.model.CvExtraction;
import com.jobplatform.model.CvVersion;
import com.jobplatform.repository.CvExtractionRepository;
import com.jobplatform.repository.CvVersionRepository;
import com.jobplatform.service.FileStorageService;
import com.jobplatform.skills.SkillRegistry;
import com.jobplatform.storage.CvFileRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Reads each CV version once, in the background, and caches the result per version.
 *
 *  - Builder CVs are already structured: READY immediately, no AI.
 *  - Uploads: text is extracted, skills are found by scanning (no AI), and, only if a key is configured, ONE validated AI
 *    reading adds work history, projects and coursework.
 *  - The same file for the same seeker reuses the earlier result.
 *  - Work is claimed atomically in the database, so duplicate requests and several app instances never read a CV twice.
 *  - Failure never blocks an application: the CV shows "Needs review" and is retried a limited number of times.
 */
@Slf4j
@Service
public class CvExtractionService {

    static final String FEATURE = "cv-extraction";
    static final long MAX_FILE_BYTES = 6L * 1024 * 1024;
    static final long STALE_RUNNING_MINUTES = 10;

    private final CvExtractionRepository extractions;
    private final CvVersionRepository versions;
    private final FileStorageService storage;
    private final CvTextExtractor textExtractor;
    private final CvStructuredExtractor structured;
    private final ApplicationAnalysisService analysis;
    private final MongoTemplate mongo;
    private final AiUsageTracker usage;
    private final TaskExecutor executor;

    public CvExtractionService(CvExtractionRepository extractions, CvVersionRepository versions, FileStorageService storage,
                               CvTextExtractor textExtractor, CvStructuredExtractor structured,
                               ApplicationAnalysisService analysis, MongoTemplate mongo, AiUsageTracker usage,
                               @Qualifier("cvTaskExecutor") TaskExecutor executor) {
        this.extractions = extractions;
        this.versions = versions;
        this.storage = storage;
        this.textExtractor = textExtractor;
        this.structured = structured;
        this.analysis = analysis;
        this.mongo = mongo;
        this.usage = usage;
        this.executor = executor;
    }

    /** Makes sure the version has a reading, started or finished. Safe to call any number of times. */
    public void ensureExtraction(CvVersion v) {
        if (extractions.findByCvVersionId(v.getId()).isPresent()) return;
        try {
            if (CvVersion.BUILDER.equals(v.getSource())) {
                extractions.save(CvExtraction.builder().cvVersionId(v.getId()).seekerId(v.getSeekerId()).contentHash(v.getContentHash())
                        .status(CvExtraction.READY).readable(true).enriched(true).content(v.getContent())
                        .uncertainFields(List.of()).schemaVersion(CvExtraction.SCHEMA_VERSION).updatedAt(Instant.now()).build());
                return;
            }
            Optional<CvExtraction> cached = extractions.findFirstBySeekerIdAndContentHashAndStatusAndSchemaVersion(
                    v.getSeekerId(), v.getContentHash(), CvExtraction.READY, CvExtraction.SCHEMA_VERSION);
            if (cached.isPresent()) {
                CvExtraction c = cached.get();
                extractions.save(CvExtraction.builder().cvVersionId(v.getId()).seekerId(v.getSeekerId()).contentHash(v.getContentHash())
                        .status(CvExtraction.READY).readable(c.isReadable()).enriched(c.isEnriched()).content(c.getContent())
                        .uncertainFields(c.getUncertainFields()).attempts(c.getAttempts()).schemaVersion(CvExtraction.SCHEMA_VERSION)
                        .updatedAt(Instant.now()).build());
                usage.record(FEATURE, "cache_hit");
                return;
            }
            CvExtraction row = extractions.save(CvExtraction.builder().cvVersionId(v.getId()).seekerId(v.getSeekerId())
                    .contentHash(v.getContentHash()).status(CvExtraction.PENDING).nextAttemptAt(Instant.now())
                    .schemaVersion(CvExtraction.SCHEMA_VERSION).updatedAt(Instant.now()).build());
            enqueue(row.getId());
        } catch (DuplicateKeyException e) {
            // another request created it first: that one owns the work
        }
    }

    void enqueue(String extractionId) {
        executor.execute(() -> {
            try {
                process(extractionId);
            } catch (RuntimeException e) {
                log.warn("CV reading task failed: {}", e.getClass().getSimpleName());
            }
        });
    }

    /** Runs one reading if, and only if, this caller wins the PENDING -> RUNNING claim. */
    public void process(String extractionId) {
        Instant now = Instant.now();
        CvExtraction row = mongo.findAndModify(
                Query.query(Criteria.where("id").is(extractionId).and("status").is(CvExtraction.PENDING)),
                new Update().set("status", CvExtraction.RUNNING).set("startedAt", now).inc("attempts", 1),
                FindAndModifyOptions.options().returnNew(true), CvExtraction.class);
        if (row == null) {
            usage.record(FEATURE, "duplicate_skipped");
            return;
        }

        CvVersion version = versions.findById(row.getCvVersionId()).orElse(null);
        if (version == null || version.getFileKey() == null) {
            finish(row, CvExtraction.FAILED, false, false, null, List.of(), null);
            return;
        }

        String text;
        try {
            text = textExtractor.extract(readFile(version.getFileKey()), CvFileRules.extensionOf(version.getFileKey()));
        } catch (CvTextExtractor.UnreadableCvException e) {
            finish(row, CvExtraction.UNREADABLE, false, false, null, List.of("unreadable"), null);
            analysis.refreshForCvVersion(version.getId());
            return;
        } catch (IOException | RuntimeException e) {
            retryOrFail(row, version);
            return;
        }

        CvSkillScanner.Scan scan = CvSkillScanner.scan(text);
        List<String> skills = new ArrayList<>();
        for (String id : scan.skillIds()) skills.add(SkillRegistry.displayName(id));
        CvContent content = CvContent.builder().skills(skills).experience(new ArrayList<>()).projects(new ArrayList<>())
                .coursework(new ArrayList<>()).excerpts(new LinkedHashMap<>(scan.excerpts())).build();

        boolean enriched = false;
        List<String> uncertain = List.of("workHistory");
        Optional<CvExtractionValidator.Validated> ai = structured.extract(version.getSeekerId(), text);
        if (ai.isPresent()) {
            CvExtractionValidator.Validated v = ai.get();
            Set<String> have = new HashSet<>(SkillRegistry.idsOf(content.getSkills()));
            for (String s : v.skills()) {
                if (have.add(SkillRegistry.idFor(s))) content.getSkills().add(s);
            }
            content.setExperience(new ArrayList<>(v.experience()));
            content.setProjects(new ArrayList<>(v.projects()));
            content.setCoursework(new ArrayList<>(v.coursework()));
            enriched = true;
            uncertain = v.uncertainFields();
        }
        // Retry the AI reading later only if AI is configured and the budget of attempts is not used up.
        Instant next = !enriched && structured.available() && row.getAttempts() < CvExtraction.MAX_ATTEMPTS
                ? Instant.now().plus(backoffMinutes(row.getAttempts()), ChronoUnit.MINUTES) : null;
        finish(row, CvExtraction.READY, true, enriched, content, uncertain, next);
        analysis.refreshForCvVersion(version.getId());
    }

    /** Re-queues due, stuck and retryable work. Bounded: at most 50 of each kind per run. */
    public void sweep() {
        Instant now = Instant.now();
        for (CvExtraction e : extractions.findTop50ByStatusAndNextAttemptAtLessThanEqual(CvExtraction.PENDING, now)) {
            enqueue(e.getId());
        }
        for (CvExtraction e : extractions.findTop50ByStatusAndStartedAtBefore(
                CvExtraction.RUNNING, now.minus(STALE_RUNNING_MINUTES, ChronoUnit.MINUTES))) {
            e.setStatus(CvExtraction.PENDING); // the worker died: make it claimable again
            e.setNextAttemptAt(now);
            extractions.save(e);
            enqueue(e.getId());
        }
        for (CvExtraction e : extractions.findTop50ByStatusAndEnrichedFalseAndAttemptsLessThanAndNextAttemptAtLessThanEqual(
                CvExtraction.READY, CvExtraction.MAX_ATTEMPTS, now)) {
            e.setStatus(CvExtraction.PENDING);
            e.setNextAttemptAt(now);
            extractions.save(e);
            enqueue(e.getId());
        }
    }

    // ── internals ────────────────────────────────────────────────────────────

    private void retryOrFail(CvExtraction row, CvVersion version) {
        if (row.getAttempts() < CvExtraction.MAX_ATTEMPTS) {
            mongo.updateFirst(Query.query(Criteria.where("id").is(row.getId())),
                    new Update().set("status", CvExtraction.PENDING)
                            .set("nextAttemptAt", Instant.now().plus(backoffMinutes(row.getAttempts()), ChronoUnit.MINUTES))
                            .set("updatedAt", Instant.now()), CvExtraction.class);
        } else {
            finish(row, CvExtraction.FAILED, false, false, null, List.of("unreadable"), null);
            analysis.refreshForCvVersion(version.getId());
        }
    }

    private void finish(CvExtraction row, String status, boolean readable, boolean enriched, CvContent content,
                        List<String> uncertain, Instant nextAttemptAt) {
        row.setStatus(status);
        row.setReadable(readable);
        row.setEnriched(enriched);
        row.setContent(content);
        row.setUncertainFields(uncertain);
        row.setNextAttemptAt(nextAttemptAt);
        row.setUpdatedAt(Instant.now());
        extractions.save(row);
    }

    private byte[] readFile(String key) throws IOException {
        Resource r = storage.loadPrivate(key);
        if (r.contentLength() > MAX_FILE_BYTES) throw new IOException("file too large");
        try (InputStream in = r.getInputStream()) {
            return in.readAllBytes();
        }
    }

    static long backoffMinutes(int attempts) {
        return attempts <= 1 ? 1 : attempts == 2 ? 5 : 15;
    }
}
