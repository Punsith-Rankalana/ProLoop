package com.jobplatform.migration;

import com.jobplatform.model.AssignmentStatus;
import com.jobplatform.model.Exam;
import com.jobplatform.model.ExamAssignment;
import com.jobplatform.model.ExamAttempt;
import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.service.impl.LocalFileStorageServiceImpl;
import com.jobplatform.storage.CvFileRules;
import com.jobplatform.storage.PrivateFileStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * One-time, idempotent data migration for Phase 1 (access control). Each step records itself in the
 * "migrations" collection and is also safe to run twice.
 *
 *  1. indexes          drop the old unique exams.listingId index, create the new ones
 *  2. cv-private       move legacy public CV files to the private store and point profiles at them
 *  3. app-backfill     statusRank on applications; CV snapshot on legacy applications
 *  4. exam-versions    version=1 on existing exams; SUBMITTED assignments for existing attempts; review report
 *
 * Disable with app.migration.enabled=false (for example in tests).
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class Phase1DataMigration implements ApplicationRunner {

    private static final String LEGACY_PREFIX = "/uploads/cv/";
    private static final int BATCH = 200;

    private final MongoTemplate mongo;
    private final LocalFileStorageServiceImpl storage;

    @Override
    public void run(ApplicationArguments args) {
        stepOnce("p1-indexes", () -> {
            indexes();
            return true;
        });
        stepOnce("p1-cv-private", this::moveLegacyCvs);
        stepOnce("p1-app-backfill", () -> {
            backfillApplications();
            return true;
        });
        stepOnce("p1-exam-versions", () -> {
            migrateExams();
            return true;
        });
    }

    /**
     * Runs a step unless it is already recorded as done. The step is recorded ONLY when it reports complete success, so a
     * record that failed (for example a database error after a file was moved) is tried again at the next start.
     */
    boolean stepOnce(String id, java.util.function.BooleanSupplier work) {
        if (mongo.exists(Query.query(Criteria.where("_id").is(id)), "migrations")) {
            log.info("Migration {} already applied", id);
            return true;
        }
        boolean complete;
        try {
            complete = work.getAsBoolean();
        } catch (RuntimeException e) {
            log.warn("Migration {} failed and will be retried at the next start: {}", id, e.toString());
            return false;
        }
        if (!complete) {
            log.warn("Migration {} did not finish for every record. It is NOT marked as done and will be retried at the next start.", id);
            return false;
        }
        mongo.insert(new Document("_id", id).append("appliedAt", new Date()), "migrations");
        log.info("Migration {} applied", id);
        return true;
    }

    // ── 1. indexes ───────────────────────────────────────────────────────────

    private void indexes() {
        IndexOperations exams = mongo.indexOps("exams");
        for (IndexInfo info : exams.getIndexInfo()) {
            boolean onlyListingId = info.getIndexFields().size() == 1
                    && "listingId".equals(info.getIndexFields().get(0).getKey());
            if (info.isUnique() && onlyListingId) {
                exams.dropIndex(info.getName());
                log.info("Dropped legacy unique index {} on exams", info.getName());
            }
        }
        // Versions must exist before the unique (listingId, version) index is built.
        mongo.updateMulti(Query.query(Criteria.where("version").exists(false)),
                new Update().set("version", 1), "exams");
        ensure("exams", new Document("listingId", 1).append("version", -1), "listing_version_unique", true);
        ensure("exam_assignments", new Document("listingId", 1).append("seekerId", 1), "listing_seeker_unique", true);
        ensure("exam_assignments", new Document("examId", 1).append("seekerId", 1), "exam_seeker", false);
        ensure("exam_attempts", new Document("listingId", 1), "attempt_listing", false);
        // Matches the applicant list sort: shortlisted first, best score, earliest, then id.
        ensure("applications", new Document("listingId", 1).append("statusRank", 1)
                .append("matchScore", -1).append("appliedAt", 1), "listing_rank", false);
        ensure("applications", new Document("seekerId", 1), "applications_seeker", false);
    }

    private void ensure(String collection, Document keys, String name, boolean unique) {
        CompoundIndexDefinition def = new CompoundIndexDefinition(keys);
        def.named(name);
        if (unique) {
            def.unique();
        }
        mongo.indexOps(collection).ensureIndex(def);
    }

    // ── 2. legacy CV files ───────────────────────────────────────────────────

    /**
     * Moves each legacy public CV into private storage and links the profile. Safe to run again: a file that was moved before
     * a database failure is found in private storage and only the link is finished. Returns false if any record failed.
     */
    boolean moveLegacyCvs() {
        PrivateFileStore store = storage.privateStore();
        Path publicCv = storage.publicBaseDirectory().resolve("cv");
        int[] counts = new int[4]; // moved, missing, unsafe, failed

        Query legacy = Query.query(Criteria.where("cvUrl").regex("^" + LEGACY_PREFIX)
                .and("cvFileKey").exists(false));
        forEachBatch(SeekerProfile.class, legacy, SeekerProfile::getId, profile -> {
            String filename = profile.getCvUrl().substring(LEGACY_PREFIX.length());
            try {
                String key = store.adoptLegacyCv(publicCv, filename);
                if (key == null) {
                    counts[CvFileRules.isValidKey("cv/" + filename) ? 1 : 2]++;
                    return;
                }
                String ext = CvFileRules.extensionOf(filename);
                mongo.updateFirst(Query.query(Criteria.where("id").is(profile.getId())),
                        new Update().set("cvFileKey", key)
                                .set("cvOriginalName", ext.isEmpty() ? "CV" : "CV." + ext)
                                .unset("cvUrl"),
                        SeekerProfile.class);
                counts[0]++;
            } catch (Exception e) {
                counts[3]++;
                log.warn("Could not migrate CV for profile {}: {}. It stays eligible for retry.", profile.getId(), e.toString());
            }
        });

        int orphans = 0;
        try {
            orphans = store.sweepLegacyCvDir(publicCv);
        } catch (Exception e) {
            counts[3]++;
            log.warn("Could not sweep legacy CV directory {}: {}. It will be retried.", publicCv, e.toString());
        }
        log.info("Legacy CVs: {} moved and re-linked, {} profile references with no file on disk, "
                        + "{} unsafe file names, {} failed (will retry), {} unreferenced files moved to private storage",
                counts[0], counts[1], counts[2], counts[3], orphans);
        return counts[3] == 0;
    }

    // ── 3. applications ──────────────────────────────────────────────────────

    private void backfillApplications() {
        rank("SHORTLISTED", 0);
        rank("PENDING", 1);
        rank("REJECTED", 2);
        // An earlier version of this step also copied each seeker's CURRENT profile CV onto their old applications. That
        // was wrong: the file may not be the one they submitted. It is no longer done. Applications whose submitted CV was
        // never recorded keep no CV, and the recruiter sees "No submitted CV on record." Databases that already ran the old
        // step are checked by Phase6DataMigration.
    }

    private void rank(String status, int rank) {
        mongo.updateMulti(Query.query(Criteria.where("statusRank").exists(false).and("status").is(status)),
                new Update().set("statusRank", rank), "applications");
    }

    // ── 4. exams ─────────────────────────────────────────────────────────────

    private void migrateExams() {
        long exams = mongo.count(new Query(), "exams");
        long attempts = mongo.count(new Query(), "exam_attempts");
        long[] report = new long[5]; // examsWithoutListing, examsWrongOwner, attemptsWithoutExam, assignmentsCreated, alreadyThere

        forEachBatch(Exam.class, new Query(), Exam::getId, exam -> {
            Listing listing = mongo.findById(exam.getListingId(), Listing.class);
            if (listing == null) {
                report[0]++;
            } else if (exam.getCompanyId() != null && !exam.getCompanyId().equals(listing.getCompanyId())) {
                report[1]++;
                log.warn("Exam {} belongs to company {} but its listing {} belongs to {}",
                        exam.getId(), exam.getCompanyId(), listing.getId(), listing.getCompanyId());
            }
        });

        // Existing attempts keep working: the seeker is recorded as already assigned (SUBMITTED).
        // Nobody else is assigned automatically; recruiters assign explicitly to shortlisted applicants.
        forEachBatch(ExamAttempt.class, new Query(), ExamAttempt::getId, attempt -> {
            Exam exam = mongo.findById(attempt.getExamId(), Exam.class);
            if (exam == null) {
                report[2]++;
                return;
            }
            try {
                mongo.insert(ExamAssignment.builder()
                        .examId(exam.getId())
                        .examVersion(exam.getVersion())
                        .listingId(exam.getListingId())
                        .companyId(exam.getCompanyId())
                        .seekerId(attempt.getSeekerId())
                        .status(AssignmentStatus.SUBMITTED)
                        .source("LEGACY_ATTEMPT")
                        .build());
                report[3]++;
            } catch (DuplicateKeyException e) {
                report[4]++;
            }
        });

        log.info("Exam data review: {} exams, {} attempts; exams whose listing is missing: {}; exams owned by a different "
                        + "company than their listing: {}; attempts whose exam is missing: {}; assignments created for "
                        + "existing attempts: {} ({} already present). No new assignments were created for anyone else.",
                exams, attempts, report[0], report[1], report[2], report[3], report[4]);
    }

    // ── helper ───────────────────────────────────────────────────────────────

    private <T> void forEachBatch(Class<T> type, Query base, Function<T, String> idOf, Consumer<T> action) {
        String lastId = null;
        while (true) {
            Query q = Query.of(base).limit(BATCH).with(Sort.by("id"));
            if (lastId != null) {
                q.addCriteria(Criteria.where("id").gt(lastId));
            }
            List<T> batch = mongo.find(q, type);
            if (batch.isEmpty()) return;
            batch.forEach(action);
            lastId = idOf.apply(batch.get(batch.size() - 1));
        }
    }
}
