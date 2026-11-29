package com.jobplatform.controller;

import com.jobplatform.ai.AiProperties;
import com.jobplatform.ai.AiRateLimiter;
import com.jobplatform.ai.SemanticMatchService;
import com.jobplatform.dto.response.SmartSearchResponse;
import com.jobplatform.model.Sector;
import com.jobplatform.model.SeekerProfile;
import com.jobplatform.repository.SeekerProfileRepository;
import com.jobplatform.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private static final int MAX_LIMIT = 25;

    private final SemanticMatchService semanticMatchService;
    private final SeekerProfileRepository seekerProfileRepository;
    private final AiRateLimiter rateLimiter;
    private final AiProperties props;

    /**
     * Free-text search, e.g. q=I know React and Node, 2 years experience
     * Any logged-in user. Seekers also get their preferred sectors factored in.
     */
    @GetMapping("/listings")
    public ResponseEntity<?> search(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String q,
            @RequestParam(required = false) Sector sector,
            @RequestParam(defaultValue = "10") int limit) {

        String query = q == null ? "" : q.trim();
        if (query.length() < 2 || query.length() > props.getMaxQueryLength()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Query must be between 2 and " + props.getMaxQueryLength() + " characters"));
        }
        if (!rateLimiter.tryAcquire(principal.getId())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
                    "message", "Too many searches. Please wait a minute and try again."));
        }

        SeekerProfile seeker = loadSeeker(principal);
        return ResponseEntity.ok(toResponse(
                semanticMatchService.search(query, seeker, sector, cap(limit))));
    }

    /** The logged-in seeker's saved profile ranked against every open listing. */
    @GetMapping("/recommended")
    @PreAuthorize("hasAnyRole('STUDENT', 'FREELANCER')")
    public ResponseEntity<?> recommended(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Sector sector,
            @RequestParam(defaultValue = "10") int limit) {

        SeekerProfile seeker = loadSeeker(principal);
        if (seeker == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Profile not found"));
        }
        return ResponseEntity.ok(toResponse(
                semanticMatchService.recommend(seeker, sector, cap(limit))));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private SeekerProfile loadSeeker(UserPrincipal principal) {
        String role = principal.getRole();
        if (!"STUDENT".equals(role) && !"FREELANCER".equals(role)) {
            return null;
        }
        return seekerProfileRepository.findByUserId(principal.getId()).orElse(null);
    }

    private static int cap(int limit) {
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }

    private static SmartSearchResponse toResponse(SemanticMatchService.Outcome outcome) {
        var items = outcome.results().stream()
                .map(r -> new SmartSearchResponse.Item(
                        r.listing().getId(),
                        r.listing().getTitle(),
                        r.listing().getCompanyName(),
                        r.listing().getSector(),
                        r.listing().getRequiredSkills(),
                        r.listing().getRequiredExperienceYears(),
                        r.match().score(),
                        r.similarity(),
                        r.match().matchedSkills(),
                        r.match().missingSkills()))
                .toList();
        return new SmartSearchResponse(outcome.mode(), items.size(), items);
    }
}
