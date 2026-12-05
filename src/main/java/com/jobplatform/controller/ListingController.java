package com.jobplatform.controller;

import com.jobplatform.ai.ListingExtractionService;
import com.jobplatform.dto.request.ExtractListingRequest;
import com.jobplatform.dto.request.ListingRequest;
import com.jobplatform.dto.response.ExtractListingResponse;
import com.jobplatform.dto.response.ListingResponse;
import com.jobplatform.dto.response.MatchedCandidateResponse;
import com.jobplatform.dto.response.PageResponse;
import com.jobplatform.model.Sector;
import com.jobplatform.security.UserPrincipal;
import com.jobplatform.service.ListingService;
import com.jobplatform.service.MatchingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/listings")
@RequiredArgsConstructor
public class ListingController {

    private final ListingService listingService;
    private final MatchingService matchingService;
    private final ListingExtractionService extractionService;

    /** Company: create a new listing. */
    @PostMapping
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ListingResponse> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ListingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(listingService.createListing(principal.getId(), request));
    }

    /**
     * Company: optional "Fill from description". Returns an editable draft; nothing is saved. Uses one AI call only when
     * the title or description changed since the last result for this draftKey. Manual posting never needs this.
     */
    @PostMapping("/extract")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ExtractListingResponse> extract(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ExtractListingRequest request) {
        ListingExtractionService.Result r = extractionService.extract(principal.getId(), request.getDraftKey(),
                request.getTitle(), request.getDescription(), request.getConfirmed());
        return ResponseEntity.ok(new ExtractListingResponse(r.draft(), r.fromCache()));
    }

    /** Company: view their own listings. */
    @GetMapping("/my")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<List<ListingResponse>> myListings(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(listingService.getCompanyListings(principal.getId()));
    }

    /** Seeker: browse all open listings, optionally filtered by sector. */
    @GetMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<List<ListingResponse>> browse(
            @RequestParam(required = false) Sector sector) {
        return ResponseEntity.ok(listingService.getOpenListings(sector));
    }

    /** Any authenticated user: get a single listing. */
    @GetMapping("/{id}")
    public ResponseEntity<ListingResponse> getOne(@PathVariable String id) {
        return ResponseEntity.ok(listingService.getListing(id));
    }

    /**
     * Company: edit an open listing. If the matching criteria change, the listing's criteria version goes up and every
     * applicant's score is marked pending and recalculated, so old and new scores are never mixed.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ListingResponse> update(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ListingRequest request) {
        return ResponseEntity.ok(listingService.updateListing(principal.getId(), id, request));
    }

    /** Company: close a listing. */
    @PutMapping("/{id}/close")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<ListingResponse> close(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(listingService.closeListing(id, principal.getId()));
    }

    /** Company: applicants of one of their own listings, ranked by score. Paginated. */
    @GetMapping("/{id}/matches")
    @PreAuthorize("hasRole('COMPANY')")
    public ResponseEntity<PageResponse<MatchedCandidateResponse>> matches(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(matchingService.findMatches(id, principal.getId(), page, size));
    }
}