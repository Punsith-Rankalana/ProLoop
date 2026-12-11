package com.jobplatform.dto.response;

import java.util.List;

/**
 * One page of one group of applicants. group is "ranked" (the current ranking) or "unranked" (not in it, with the reason on each
 * row). Both totals are always given so the screen can show both sections.
 */
public record RankedApplicantsPage(String group, List<MatchedCandidateResponse> items, int page, int size, long totalItems,
                                   int totalPages, boolean hasMore, long rankedTotal, long unrankedTotal,
                                   int listingCriteriaVersion, int scoringVersion) {
}
