package com.jobplatform.controller;

import com.jobplatform.exception.ResourceNotFoundException;
import com.jobplatform.matching.SearchFilters;
import com.jobplatform.matching.VacancySearchService;
import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.model.WorkMode;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Seeker-side matching. Uses no AI service, so it works without a Gemini key and costs nothing per request. */
@RestController
@RequestMapping("/api/matching")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
public class MatchingController {

    private final VacancySearchService searchService;
    private final SeekerProfileRepository seekerProfileRepository;

    /**
     * Filters are explicit and hard: remoteOnly=true, partTimeOnly=true, sector, employmentType, workMode, category.
     * The response has one topMatch (or null), the rest in items (paged), and emptyState when nothing fits.
     */
    @GetMapping("/vacancies")
    public ResponseEntity<VacancySearchService.Result> vacancies(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Sector sector,
            @RequestParam(required = false) EmploymentType employmentType,
            @RequestParam(required = false) WorkMode workMode,
            @RequestParam(required = false) JobCategory category,
            @RequestParam(defaultValue = "false") boolean remoteOnly,
            @RequestParam(defaultValue = "false") boolean partTimeOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        SeekerProfile seeker = seekerProfileRepository.findByUserId(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Profile not found"));
        SearchFilters filters = new SearchFilters(
                sector,
                partTimeOnly ? EmploymentType.PART_TIME : employmentType,
                remoteOnly ? WorkMode.REMOTE : workMode,
                category);
        return ResponseEntity.ok(searchService.search(seeker, filters, page, size));
    }
}
