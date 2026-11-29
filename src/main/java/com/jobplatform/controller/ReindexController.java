package com.jobplatform.controller;

import com.jobplatform.ai.AiUnavailableException;
import com.jobplatform.ai.EmbeddingIndexService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/ai")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ReindexController {

    private final EmbeddingIndexService indexService;

    /**
     * Builds embeddings for existing listings and seeker profiles.
     * force=false only does the ones that are missing or changed; force=true redoes everything.
     */
    @PostMapping("/reindex")
    public ResponseEntity<?> reindex(@RequestParam(defaultValue = "false") boolean force) {
        try {
            return ResponseEntity.ok(indexService.reindexAll(force));
        } catch (AiUnavailableException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", e.getMessage()));
        }
    }
}
