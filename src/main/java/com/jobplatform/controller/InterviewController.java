package com.jobplatform.controller;

import com.jobplatform.dto.request.InterviewRequest;
import com.jobplatform.dto.request.RescheduleRequest;
import com.jobplatform.dto.response.InterviewResponse;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.InterviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/interviews")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService interviewService;

    /** Company: schedule an interview for an application. */
    @PostMapping
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<InterviewResponse> schedule(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody InterviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(interviewService.schedule(principal.getId(), request));
    }

    /** Seeker: view all their upcoming interviews. */
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<List<InterviewResponse>> myInterviews(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(interviewService.getSeekerInterviews(principal.getId()));
    }

    /** Company: view all interviews across all their listings. */
    @GetMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<List<InterviewResponse>> companyInterviews(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(interviewService.getCompanyInterviews(principal.getId()));
    }

    /** Company: view interviews for a specific listing. */
    @GetMapping("/listing/{listingId}")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<List<InterviewResponse>> listingInterviews(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(
                interviewService.getListingInterviews(listingId, principal.getId()));
    }

    /** Company: reschedule an interview. */
    @PutMapping("/{id}/reschedule")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<InterviewResponse> reschedule(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RescheduleRequest request) {
        return ResponseEntity.ok(
                interviewService.reschedule(id, principal.getId(), request));
    }

    /** Company or Seeker: cancel an interview. */
    @PutMapping("/{id}/cancel")
    public ResponseEntity<InterviewResponse> cancel(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(interviewService.cancel(id, principal.getId()));
    }

    /** Company: mark an interview as completed. */
    @PutMapping("/{id}/complete")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<InterviewResponse> complete(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(interviewService.complete(id, principal.getId()));
    }
}