package com.jobplatform.controller;

import com.jobplatform.dto.request.AssignExamRequest;
import com.jobplatform.dto.request.ExamRequest;
import com.jobplatform.dto.request.ReviewAttemptRequest;
import com.jobplatform.dto.request.SubmitAttemptRequest;
import com.jobplatform.dto.response.AssignExamResponse;
import com.jobplatform.dto.response.ExamAssignmentResponse;
import com.jobplatform.dto.response.ExamAttemptResponse;
import com.jobplatform.dto.response.ExamResponse;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.ExamService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;

    /** Company: save an exam for a listing as a new version. Earlier versions are kept. */
    @PostMapping("/listing/{listingId}")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ExamResponse> create(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ExamRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(examService.createExam(principal.getId(), listingId, request));
    }

    /** Company: get full exam with correct answers for preview. */
    @GetMapping("/listing/{listingId}/preview")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<?> getExamPreview(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return examService.getExamForCompany(listingId, principal.getId())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.ok(Map.of("hasExam", false)));
    }

    /** Seeker: the exam assigned to them for this listing (correct answers masked). No assignment, no exam. */
    @GetMapping("/listing/{listingId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<?> getExamForListing(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return examService.getExamForSeeker(listingId, principal.getId())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.ok(Map.of("hasExam", false)));
    }

    /** Company: assign the newest exam version to shortlisted applicants of one of their listings. */
    @PostMapping("/listing/{listingId}/assignments")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<AssignExamResponse> assign(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AssignExamRequest request) {
        return ResponseEntity.ok(examService.assignExam(principal.getId(), listingId, request));
    }

    /** Company: who has been assigned the exam for this listing, and whether they submitted. */
    @GetMapping("/listing/{listingId}/assignments")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<List<ExamAssignmentResponse>> assignments(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(examService.getAssignments(listingId, principal.getId()));
    }

    /** Company: all attempts for a listing across every exam version. */
    @GetMapping("/listing/{listingId}/attempts")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<List<ExamAttemptResponse>> listingAttempts(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(examService.getAttemptsForListing(listingId, principal.getId()));
    }

    /** Company: mark the open-ended answers of one attempt against the rubric. Updates the percentage. */
    @PutMapping("/attempts/{attemptId}/review")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ExamAttemptResponse> review(
            @PathVariable String attemptId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ReviewAttemptRequest request) {
        return ResponseEntity.ok(examService.reviewAttempt(principal.getId(), attemptId, request));
    }

    /** Seeker: submit answers. Auto-scored immediately. */
    @PostMapping("/{examId}/attempt")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<ExamAttemptResponse> submit(
            @PathVariable String examId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SubmitAttemptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(examService.submitAttempt(principal.getId(), examId, request));
    }

    /** Company: view all attempts for an exam, sorted by score desc. */
    @GetMapping("/{examId}/attempts")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<List<ExamAttemptResponse>> getAttempts(
            @PathVariable String examId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(examService.getAttempts(examId, principal.getId()));
    }

    /** Seeker: view all of their exam attempts. */
    @GetMapping("/my-attempts")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<List<ExamAttemptResponse>> getMyAttempts(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(examService.getMyAttempts(principal.getId()));
    }

    /** Seeker: check if they have already attempted and get their score. */
    @GetMapping("/{examId}/my-attempt")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<?> getMyAttempt(
            @PathVariable String examId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return examService.getMyAttempt(principal.getId(), examId)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.ok(Map.of("attempted", false)));
    }
}