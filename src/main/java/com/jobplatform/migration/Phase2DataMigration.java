package com.jobplatform.migration;

import com.jobplatform.listing.ListingStructurer;
import com.jobplatform.model.Listing;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.skills.SkillRegistry;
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
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.TextIndexDefinition;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Phase 2 data migration: indexes for the real vacancy queries, rule-based structure for older listings, skill ids
 * for seeker profiles. Idempotent, recorded in "migrations". Uses NO AI calls: older listings only get safe suggestions
 * (skill ids from the registry, role families and category from the title, work mode and employment type only when
 * the text states them clearly) and are marked structureSource=INFERRED.
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class Phase2DataMigration implements ApplicationRunner {

    private static final int BATCH = 200;

    private final MongoTemplate mongo;

    @Override
    public void run(ApplicationArguments args) {
        step("p2-indexes", this::indexes);
        step("p2-listing-structure", this::structureListings);
        step("p2-seeker-skill-ids", this::seekerSkillIds);
    }

    private void step(String id, Runnable work) {
        if (mongo.exists(Query.query(Criteria.where("_id").is(id)), "migrations")) {
            log.info("Migration {} already applied", id);
            return;
        }
        work.run();
        mongo.insert(new Document("_id", id).append("appliedAt", new Date()), "migrations");
        log.info("Migration {} applied", id);
    }

    // ── indexes ──────────────────────────────────────────────────────────────

    /**
     * Shapes the vacancy shortlist queries use (all start from status=OPEN, not expired, newest first):
     *   skill/role lookups  -> multikey index on the id array, then status, then createdAt for the cut-off
     *   browse by track     -> status, openUntil, sector
     *   text on title and responsibilities -> the one text index
     */
    private void indexes() {
        compound("listings", new Document("status", 1).append("openUntil", 1).append("sector", 1), "open_by_track", false);
        compound("listings", new Document("requiredSkillIds", 1).append("status", 1).append("createdAt", -1), "req_skill_open_new", false);
        compound("listings", new Document("preferredSkillIds", 1).append("status", 1).append("createdAt", -1), "pref_skill_open_new", false);
        compound("listings", new Document("roleFamilyIds", 1).append("status", 1).append("createdAt", -1), "role_open_new", false);

        TextIndexDefinition text = new TextIndexDefinition.TextIndexDefinitionBuilder()
                .named("listing_text")
                .onField("title", 10F)
                .onField("responsibilities", 4F)
                .onField("description", 1F)
                .build();
        mongo.indexOps("listings").ensureIndex(text);

        compound("listing_extractions", new Document("recruiterId", 1).append("draftKey", 1), "recruiter_draft_unique", true);
        Index ttl = new Index("createdAt", Sort.Direction.ASC);
        ttl.named("extraction_ttl");
        ttl.expire(30, TimeUnit.DAYS);
        mongo.indexOps("listing_extractions").ensureIndex(ttl);

        compound("seeker_profiles", new Document("skillIds", 1), "seeker_skill_ids", false);
    }

    private void compound(String collection, Document keys, String name, boolean unique) {
        CompoundIndexDefinition def = new CompoundIndexDefinition(keys);
        def.named(name);
        if (unique) {
            def.unique();
        }
        mongo.indexOps(collection).ensureIndex(def);
    }

    // ── listings ─────────────────────────────────────────────────────────────

    private void structureListings() {
        int[] counts = new int[1];
        Query unstructured = Query.query(new Criteria().orOperator(
                Criteria.where("structureVersion").exists(false), Criteria.where("structureVersion").is(0)));
        forEachBatch(Listing.class, unstructured, Listing::getId, listing -> {
            ListingStructurer.Inferred inferred = ListingStructurer.inferLegacy(
                    listing.getTitle(), listing.getDescription(), listing.getRequiredSkills());
            Update u = new Update()
                    .set("requiredSkillIds", inferred.structure().requiredSkillIds())
                    .set("preferredSkillIds", List.of())
                    .set("roleFamilyIds", inferred.structure().roleFamilyIds())
                    .set("category", inferred.category())
                    .set("openUntil", ListingStructurer.NO_DEADLINE)
                    .set("experienceRequired", true)
                    .set("criteriaVersion", 1)
                    .set("structureVersion", 1)
                    .set("structureSource", "INFERRED")
                    .set("inputFingerprint", ListingStructurer.fingerprint(
                            ListingStructurer.normaliseText(listing.getTitle()),
                            ListingStructurer.normaliseText(listing.getDescription()),
                            String.join(",", inferred.structure().requiredSkillIds())));
            if (inferred.workMode() != null) u.set("workMode", inferred.workMode());
            if (inferred.employmentType() != null) u.set("employmentType", inferred.employmentType());
            mongo.updateFirst(Query.query(Criteria.where("id").is(listing.getId())), u, Listing.class);
            counts[0]++;
        });
        log.info("Structured {} older listings from title, description and skills (rules only, no AI calls)", counts[0]);
    }

    // ── seekers ──────────────────────────────────────────────────────────────

    private void seekerSkillIds() {
        int[] counts = new int[1];
        forEachBatch(SeekerProfile.class, Query.query(Criteria.where("skillIds").exists(false)), SeekerProfile::getId, p -> {
            mongo.updateFirst(Query.query(Criteria.where("id").is(p.getId())),
                    new Update().set("skillIds", SkillRegistry.idsOf(p.getSkills())), SeekerProfile.class);
            counts[0]++;
        });
        log.info("Added skill ids to {} seeker profiles", counts[0]);
    }

    private <T> void forEachBatch(Class<T> type, Query base, java.util.function.Function<T, String> idOf, Consumer<T> action) {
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
