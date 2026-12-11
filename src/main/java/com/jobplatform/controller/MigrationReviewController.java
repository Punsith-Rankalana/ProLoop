package com.jobplatform.controller;

import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Records the migrations could not decide on their own and left for a person to check. Read-only. */
@RestController
@RequestMapping("/api/admin/migration-review")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class MigrationReviewController {

    private final MongoTemplate mongo;

    @GetMapping
    public ResponseEntity<List<Document>> list() {
        return ResponseEntity.ok(mongo.find(new Query().limit(200), Document.class, "migration_review"));
    }
}
