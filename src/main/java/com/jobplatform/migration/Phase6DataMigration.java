package com.jobplatform.migration;

import com.jobplatform.cv.AnalysisBuilder;
import com.jobplatform.listing.ListingStructurer;
import com.jobplatform.migration.LegacyCvAttachmentRules.Verdict;
import com.jobplatform.model.Application;
import com.jobplatform.model.ApplicationAnalysis;
import com.jobplatform.model.Listing;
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
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Phase 6: corrections found in review. Idempotent, recorded in "migrations", and a step is recorded ONLY when it succeeded for
 * every record, so a failed record is retried at the next start. No AI calls.
 *
 *  p6-indexes             indexes for the paged Listings query and the ranked-applicants query
 *  p6-listing-open-until  makes sure every listing has openUntil (closing time), the one field all "is it open?" checks use
 *  p6-cv-attachment-review  checks CVs attached to old applications. Removes an attachment only when the data proves it is
 *                         wrong (the file is newer than the application). Valid ones are kept. Unprovable ones are written to
 *                         the "migration_review" collection and logged, and are NOT changed.
 *  p6-score-versions      stamps the scoring version on existing calculated scores so they stay in the current ranking
 */
@Slf4j
@Component
@Order(6)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class Phase6DataMigration implements ApplicationRunner {

    private static final int BATCH = 200;
    static final String REVIEW_COLLECTION = "migration_review";

    private final MongoTemplate mongo;
    private final LocalFileStorageServiceImpl storage;

    @Override
    public void run(ApplicationArguments args) {
        stepOnce("p6-indexes", () -> {
            indexes();
            return true;
        });
        stepOnce("p6-listing-open-until", this::listingOpenUntil);
        stepOnce("p6-cv-attachment-review", this::reviewCvAttachments);
        stepOnce("p6-score-versions", () -> {
            scoreVersions();
            return true;
        });
    }

    boolean stepOnce(String id, BooleanSupplier work) {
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

    // ── indexes ──────────────────────────────────────────────────────────────

    /**
     * The Listings page filters status = OPEN, optional sector, openUntil > now, and sorts newest first with the id as tie-breaker.
     * Equality fields first, then the sort fields, with the range field last, so one index serves filter and sort:
     *   status + createdAt desc + _id desc + openUntil        (all tracks)
     *   status + sector + createdAt desc + _id desc + openUntil (one track)
     * The ranked-applicants query filters one listing and one criteria version and sorts by score.
     */
    private void indexes() {
        index("listings", new Document("status", 1).append("createdAt", -1).append("_id", -1).append("openUntil", 1), "browse_open_new");
        index("listings", new Document("status", 1).append("sector", 1).append("createdAt", -1).append("_id", -1).append("openUntil", 1), "browse_sector_new");
        index("applications", new Document("listingId", 1).append("scoreCriteriaVersion", 1).append("matchScore", -1).append("appliedAt", 1), "listing_ranked");
    }

    private void index(String collection, Document keys, String name) {
        CompoundIndexDefinition def = new CompoundIndexDefinition(keys);
        def.named(name);
        mongo.indexOps(collection).ensureIndex(def);
    }

    // ── closing time ─────────────────────────────────────────────────────────

    boolean listingOpenUntil() {
        int[] failed = new int[1];
        int[] done = new int[1];
        forEachBatch(Listing.class, Query.query(Criteria.where("openUntil").exists(false)), Listing::getId, l -> {
            try {
                Instant until = l.getClosesAt() != null ? l.getClosesAt() : ListingStructurer.NO_DEADLINE;
                mongo.updateFirst(Query.query(Criteria.where("id").is(l.getId())), new Update().set("openUntil", until), Listing.class);
                done[0]++;
            } catch (RuntimeException e) {
                failed[0]++;
            }
        });
        log.info("Closing time set on {} listings that had none ({} failed, will retry)", done[0], failed[0]);
        return failed[0] == 0;
    }

    // ── CV attachments of old applications ───────────────────────────────────

    boolean reviewCvAttachments() {
        PrivateFileStore store = storage.privateStore();
        Instant timesTrustedBefore = ledgerTime("p1-cv-private").orElse(Instant.now());
        // Applications made after CV versions existed record the exact version themselves and are never second-guessed.
        Instant versionAwareSince = ledgerTime("p4-indexes").orElse(Instant.now());
        int[] c = new int[5]; // valid, incorrect (removed), ambiguous (reported), failed, trusted
        forEachBatch(Application.class, Query.query(Criteria.where("cvFileKey").ne(null)), Application::getId, app -> {
            try {
                if (app.getAppliedAt() != null && !app.getAppliedAt().isBefore(versionAwareSince)) {
                    c[4]++;
                    return;
                }
                Path file = store.resolve(app.getCvFileKey());
                Instant modified = file != null && Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toInstant() : null;
                Verdict verdict = LegacyCvAttachmentRules.classify(app.getAppliedAt(), modified, timesTrustedBefore);
                switch (verdict) {
                    case VALID -> c[0]++;
                    case INCORRECT -> {
                        removeAttachment(app);
                        c[1]++;
                    }
                    case AMBIGUOUS -> {
                        report(app, modified == null ? "The CV file is missing or the application has no date" : "The file time cannot be trusted");
                        c[2]++;
                    }
                }
            } catch (Exception e) {
                c[3]++;
                log.warn("Could not review the CV attachment of application {}: {}. It stays eligible for retry.", app.getId(), e.toString());
            }
        });
        log.info("CV attachments: {} kept as valid, {} removed as provably wrong, {} reported for manual review (collection {}), "
                + "{} made with version-aware code and left alone, {} failed (will retry)", c[0], c[1], c[2], REVIEW_COLLECTION, c[4], c[3]);
        return c[3] == 0;
    }

    /** The file did not exist when the application was made, so it cannot have been submitted. */
    private void removeAttachment(Application app) {
        mongo.updateFirst(Query.query(Criteria.where("id").is(app.getId())),
                new Update().unset("cvFileKey").unset("cvOriginalName").unset("cvVersionId").unset("cvVersionNumber")
                        .set("scoreStatus", "LEGACY").set("scoreCriteriaVersion", 0).set("scoreScoringVersion", 0),
                Application.class);
        if (app.getCvVersionId() != null) {
            // Results calculated from a CV that was never submitted must not stay on record.
            mongo.remove(Query.query(Criteria.where("applicationId").is(app.getId()).and("cvVersionId").is(app.getCvVersionId())),
                    ApplicationAnalysis.class);
        }
        mongo.remove(Query.query(Criteria.where("_id").is("cv-attachment:" + app.getId())), REVIEW_COLLECTION);
    }

    private void report(Application app, String reason) {
        mongo.save(new Document("_id", "cv-attachment:" + app.getId()).append("kind", "CV_ATTACHMENT_UNVERIFIED")
                .append("applicationId", app.getId()).append("seekerId", app.getSeekerId()).append("listingId", app.getListingId())
                .append("cvFileKey", app.getCvFileKey()).append("reason", reason).append("detectedAt", new Date()), REVIEW_COLLECTION);
    }

    private java.util.Optional<Instant> ledgerTime(String id) {
        Document d = mongo.findById(id, Document.class, "migrations");
        return d != null && d.get("appliedAt") instanceof Date date ? java.util.Optional.of(date.toInstant()) : java.util.Optional.empty();
    }

    // ── score versions ───────────────────────────────────────────────────────

    private void scoreVersions() {
        long n = mongo.updateMulti(Query.query(Criteria.where("scoreStatus").in("CURRENT", "NEEDS_REVIEW").and("scoreScoringVersion").exists(false)),
                new Update().set("scoreScoringVersion", AnalysisBuilder.SCORING_VERSION), Application.class).getModifiedCount();
        log.info("Scoring version stamped on {} existing scores", n);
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
