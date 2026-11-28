package com.jobplatform.service;

import com.jobplatform.dto.response.MatchedCandidateResponse;

import java.util.List;

public interface MatchingService {

    /**
     * Returns all seeker profiles that have at least one skill match against
     * the listing, sorted by match score descending.
     *
     * Score breakdown (100 pts total):
     *   60 pts — skill overlap: 60 × (matchedSkills / requiredSkills)
     *   20 pts — sector preference: seeker has the listing's sector in preferredSectors
     *   20 pts — experience: seeker.yearsOfExperience >= listing.requiredExperienceYears
     *
     * Candidates with a score of 0 are excluded.
     */
    List<MatchedCandidateResponse> findMatches(String listingId);
}