package com.jobplatform.controller;

import com.jobplatform.dto.request.GenerateExamRequest;
import com.jobplatform.dto.request.UpdateExamDraftRequest;
import com.jobplatform.dto.response.ExamDraftResponse;
import com.jobplatform.exam.ExamGenerationService;
import com.jobplatform.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Recruiter exam drafts. A draft is private working space: nothing here can be assigned. Approving a draft creates the new
 * immutable exam version that is assigned to shortlisted applicants (POST /api/exams/listing/{id}/assignments).
 */
@RestController
@RequestMapping("/api/exams/drafts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('COMPANY')")
public class ExamDraftController {

    private final ExamGenerationService generation;

    /** Generates a draft with AI (one call). The same request again returns the same draft. */
    @PostMapping("/generate")
    public ResponseEntity<ExamDraftResponse> generate(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody GenerateExamRequest r) {
        return ResponseEntity.ok(generation.generate(p.getId(), r));
    }

    @GetMapping
    public ResponseEntity<List<ExamDraftResponse>> list(@AuthenticationPrincipal UserPrincipal p, @RequestParam String listingId) {
        return ResponseEntity.ok(generation.list(p.getId(), listingId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExamDraftResponse> get(@AuthenticationPrincipal UserPrincipal p, @PathVariable String id) {
        return ResponseEntity.ok(generation.get(p.getId(), id));
    }

    /** Saves the recruiter's edits. Works without AI. */
    @PutMapping("/{id}")
    public ResponseEntity<ExamDraftResponse> update(@AuthenticationPrincipal UserPrincipal p, @PathVariable String id,
                                                    @Valid @RequestBody UpdateExamDraftRequest r) {
        return ResponseEntity.ok(generation.update(p.getId(), id, r));
    }

    /** Replaces one question with a freshly generated one (one AI call). Other questions are not touched. */
    @PostMapping("/{id}/questions/{index}/regenerate")
    public ResponseEntity<ExamDraftResponse> regenerate(@AuthenticationPrincipal UserPrincipal p, @PathVariable String id,
                                                        @PathVariable int index, @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(generation.regenerateQuestion(p.getId(), id, index, body == null ? null : body.get("instruction")));
    }

    /** Publishes the draft as a new immutable exam version. Safe to repeat. */
    @PostMapping("/{id}/approve")
    public ResponseEntity<ExamDraftResponse> approve(@AuthenticationPrincipal UserPrincipal p, @PathVariable String id) {
        return ResponseEntity.ok(generation.approve(p.getId(), id));
    }

    /** Copies an exam into a new draft for the same or another vacancy of the company. No AI. */
    @PostMapping("/from-exam/{examId}")
    public ResponseEntity<ExamDraftResponse> duplicate(@AuthenticationPrincipal UserPrincipal p, @PathVariable String examId,
                                                       @RequestParam(required = false) String listingId) {
        return ResponseEntity.ok(generation.duplicate(p.getId(), examId, listingId));
    }
}
