package com.jobplatform.controller;

import com.jobplatform.dto.request.ApplicationRequest;
import com.jobplatform.dto.request.ApplicationStatusRequest;
import com.jobplatform.dto.response.ApplicationResponse;
import com.jobplatform.dto.response.PageResponse;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.ApplicationService;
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
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;
    private final com.jobplatform.cv.ApplicationAnalysisService analysisService;

    /** Seeker: apply to a listing. */
    @PostMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<ApplicationResponse> apply(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(applicationService.apply(principal.getId(), request));
    }

    /** Seeker: view all their applications. */
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<List<ApplicationResponse>> myApplications(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(applicationService.getMyApplications(principal.getId()));
    }

    /** Seeker: check if already applied to a specific listing. */
    @GetMapping("/check/{listingId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<Map<String, Boolean>> checkApplied(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String listingId) {
        boolean applied = applicationService.hasApplied(principal.getId(), listingId);
        return ResponseEntity.ok(Map.of("applied", applied));
    }

    /** Company: view all applications for one of their listings. */
    @GetMapping("/listing/{listingId}")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<PageResponse<ApplicationResponse>> listingApplications(
            @PathVariable String listingId,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(
                applicationService.getListingApplications(listingId, principal.getId(), page, size));
    }

    /** Company: shortlist or reject an application. */
    /**
     * Company: the criteria match, matched requirements with supporting excerpts, relevant experience and review flags for
     * one applicant's SUBMITTED CV. No names, photos or ages. The shortlist decision stays with the recruiter.
     */
    @GetMapping("/{id}/evidence")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<com.jobplatform.dto.response.EvidenceResponse> evidence(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(analysisService.evidenceFor(id, principal.getId()));
    }

    /** Company: recalculate one applicant. Safe to repeat: finished work is reused, pending work is not duplicated. */
    @PostMapping("/{id}/refresh-analysis")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<com.jobplatform.dto.response.EvidenceResponse> refresh(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        analysisService.refreshOne(id, principal.getId());
        return ResponseEntity.ok(analysisService.evidenceFor(id, principal.getId()));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ApplicationResponse> updateStatus(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ApplicationStatusRequest request) {
        return ResponseEntity.ok(
                applicationService.updateStatus(id, principal.getId(), request));
    }
}