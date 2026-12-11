package com.jobplatform.migration;

import com.jobplatform.model.CvExtraction;
import com.jobplatform.model.CvVersion;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.service.impl.LocalFileStorageServiceImpl;
import com.jobplatform.storage.PrivateFileStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Phase 4 data migration (idempotent, recorded in "migrations", no AI calls):
 *  1. indexes for CV versions, readings, analyses
 *  2. every profile that already has an uploaded CV gets a CV version (UPLOAD) and a PENDING reading. The readings are
 *     done gradually by the background sweeper (at most 50 per run), so no burst of AI calls happens at startup.
 *  3. existing applications that carried that file point at the version; the rest are marked LEGACY (scored from the
 *     profile before CV versions existed, not comparable with CV-based scores).
 */
@Slf4j
@Component
@Order(4)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class Phase4DataMigration implements ApplicationRunner {

    private static final int BATCH = 200;

    private final MongoTemplate mongo;
    private final LocalFileStorageServiceImpl storage;

    @Override
    public void run(ApplicationArguments args) {
        stepOnce("p4-indexes", () -> {
            indexes();
            return true;
        });
        stepOnce("p4-legacy-cv-versions", this::legacyVersions);
        stepOnce("p4-application-backfill", () -> {
            applications();
            return true;
        });
    }

    /** Recorded as done only when it reports full success, so failed records are retried at the next start. */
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

    private void indexes() {
        index("cv_versions", new Document("seekerId", 1).append("version", -1), "seeker_version_unique", true);
        index("cv_versions", new Document("seekerId", 1).append("contentHash", 1), "seeker_hash_unique", true);
        index("cv_extractions", new Document("cvVersionId", 1), "version_unique", true);
        index("cv_extractions", new Document("status", 1).append("nextAttemptAt", 1), "work_queue", false);
        index("cv_extractions", new Document("seekerId", 1).append("contentHash", 1).append("status", 1), "reuse_lookup", false);
        index("application_analyses", new Document("applicationId", 1).append("cvVersionId", 1)
                .append("criteriaVersion", 1).append("scoringVersion", 1), "analysis_unique", true);
        index("application_analyses", new Document("applicationId", 1).append("computedAt", -1), "analysis_latest", false);
        index("applications", new Document("cvVersionId", 1).append("_id", 1), "by_cv_version", false);
    }

    private void index(String collection, Document keys, String name, boolean unique) {
        CompoundIndexDefinition def = new CompoundIndexDefinition(keys);
        def.named(name);
        if (unique) {
            def.unique();
        }
        mongo.indexOps(collection).ensureIndex(def);
    }

    boolean legacyVersions() {
        PrivateFileStore store = storage.privateStore();
        int[] counts = new int[4]; // created, alreadyThere, missingFile, failed
        forEachBatch(SeekerProfile.class, Query.query(Criteria.where("cvFileKey").ne(null)), SeekerProfile::getId, p -> {
            try {
                Path file = store.resolve(p.getCvFileKey());
                if (file == null || !Files.isRegularFile(file)) {
                    counts[2]++;
                    return;
                }
                String hash = sha256(Files.readAllBytes(file));
                boolean exists = mongo.exists(Query.query(Criteria.where("seekerId").is(p.getUserId()).and("contentHash").is(hash)), CvVersion.class);
                if (exists) {
                    counts[1]++;
                    return;
                }
                long next = mongo.count(Query.query(Criteria.where("seekerId").is(p.getUserId())), CvVersion.class) + 1;
                String name = p.getCvOriginalName() != null ? p.getCvOriginalName() : "CV";
                CvVersion v = mongo.insert(CvVersion.builder().seekerId(p.getUserId()).version((int) next).source(CvVersion.UPLOAD)
                        .label(name).originalName(name).fileKey(p.getCvFileKey()).contentHash(hash).createdAt(Instant.now()).build());
                mongo.insert(CvExtraction.builder().cvVersionId(v.getId()).seekerId(p.getUserId()).contentHash(hash)
                        .status(CvExtraction.PENDING).nextAttemptAt(Instant.now()).schemaVersion(CvExtraction.SCHEMA_VERSION)
                        .updatedAt(Instant.now()).build());
                counts[0]++;
            } catch (Exception e) {
                counts[3]++;
                log.warn("Could not create a CV version for profile {}: {}. It stays eligible for retry.", p.getId(), e.getClass().getSimpleName());
            }
        });
        log.info("Legacy CVs: {} versions created (reading queued), {} already present, {} profiles whose file is missing, {} failed (will retry)",
                counts[0], counts[1], counts[2], counts[3]);
        return counts[3] == 0;
    }

    private void applications() {
        int[] linked = new int[1];
        forEachBatch(CvVersion.class, Query.query(Criteria.where("source").is(CvVersion.UPLOAD)), CvVersion::getId, v -> {
            var result = mongo.updateMulti(
                    Query.query(Criteria.where("seekerId").is(v.getSeekerId()).and("cvFileKey").is(v.getFileKey()).and("cvVersionId").exists(false)),
                    new Update().set("cvVersionId", v.getId()).set("cvVersionNumber", v.getVersion()).set("scoreStatus", "PENDING_CV"),
                    "applications");
            linked[0] += (int) result.getModifiedCount();
        });
        long legacy = mongo.updateMulti(Query.query(Criteria.where("scoreStatus").exists(false)),
                new Update().set("scoreStatus", "LEGACY"), "applications").getModifiedCount();
        log.info("Applications: {} linked to their CV version (re-scored in the background), {} marked LEGACY", linked[0], legacy);
    }

    private static String sha256(byte[] data) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) sb.append(String.format("%02x", b));
        return sb.toString();
    }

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
