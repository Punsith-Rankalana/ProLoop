package com.jobplatform.controller;

import com.jobplatform.dto.request.RatingRequest;
import com.jobplatform.dto.response.RatingResponse;
import com.jobplatform.dto.response.SeekerRatingSummaryResponse;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.RatingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ratings")
@RequiredArgsConstructor
public class RatingController {

    private final RatingService ratingService;

    /** Company: submit a rating for a seeker after a completed interview. */
    @PostMapping
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<RatingResponse> rate(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RatingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ratingService.rateSeeker(principal.getId(), request));
    }

    /** Any authenticated user: view a seeker's rating summary. */
    @GetMapping("/seeker/{seekerId}")
    public ResponseEntity<SeekerRatingSummaryResponse> getSeekerRatings(
            @PathVariable String seekerId) {
        return ResponseEntity.ok(ratingService.getSeekerRatings(seekerId));
    }

    /** Seeker: view their own ratings. */
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<SeekerRatingSummaryResponse> myRatings(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ratingService.getSeekerRatings(principal.getId()));
    }
}