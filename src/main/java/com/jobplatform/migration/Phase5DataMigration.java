package com.jobplatform.migration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * Phase 5: indexes for exam drafts. No data changes are needed: exams, questions and attempts written before open-ended
 * questions existed have no type or points, and are read as multiple-choice questions worth one point each.
 */
@Slf4j
@Component
@Order(5)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class Phase5DataMigration implements ApplicationRunner {

    private final MongoTemplate mongo;

    @Override
    public void run(ApplicationArguments args) {
        String id = "p5-indexes";
        if (mongo.exists(Query.query(Criteria.where("_id").is(id)), "migrations")) {
            log.info("Migration {} already applied", id);
            return;
        }
        index(new Document("companyId", 1).append("listingId", 1).append("updatedAt", -1), "drafts_by_listing");
        index(new Document("companyId", 1).append("listingId", 1).append("inputFingerprint", 1), "drafts_by_request");
        mongo.insert(new Document("_id", id).append("appliedAt", new Date()), "migrations");
        log.info("Migration {} applied", id);
    }

    private void index(Document keys, String name) {
        CompoundIndexDefinition def = new CompoundIndexDefinition(keys);
        def.named(name);
        mongo.indexOps("exam_drafts").ensureIndex(def);
    }
}
