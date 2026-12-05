package com.jobplatform.controller;

import com.jobplatform.ai.AiUnavailableException;
import com.jobplatform.ai.AiUsageTracker;
import com.jobplatform.ai.EmbeddingIndexService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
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
    private final AiUsageTracker usageTracker;

    /**
     * Gives a small, capped batch of items a vector (open listings first, then seeker profiles).
     * Disabled unless app.ai.bulk-reindex-enabled=true. Each call embeds at most
     * min(maxItems, app.ai.reindex-max-items-per-run) items, so cost per call is bounded; call again for more.
     */
    @PostMapping("/reindex")
    public ResponseEntity<?> reindex(@RequestParam(defaultValue = "50") int maxItems) {
        try {
            return ResponseEntity.ok(indexService.reindexBatch(maxItems));
        } catch (AiUnavailableException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", e.getMessage()));
        }
    }

    /** AI activity per feature since the last restart: calls, cache hits, failures, characters sent. */
    @GetMapping("/usage")
    public ResponseEntity<Map<String, Map<String, Long>>> usage() {
        return ResponseEntity.ok(usageTracker.snapshot());
    }
}
