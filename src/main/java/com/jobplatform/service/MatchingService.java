package com.jobplatform.service;

import com.jobplatform.dto.response.RankedApplicantsPage;

public interface MatchingService {

    /**
     * The recruiter's ranking of one vacancy's applicants, in two groups.
     *
     * "ranked": applicants whose score is ready AND was calculated against the vacancy's CURRENT criteria version and the
     * current scoring version. They get a rank number and a percentage, ordered by score (desc), applied time (asc), id (asc).
     * "unranked": everyone else who is not rejected (CV still being read, score being recalculated, older profile-based score),
     * shown without a rank or a current percentage, with the reason in scoreStatus.
     *
     * Only the company that owns the vacancy may call this (anyone else gets "not found"). It never scans seekers who did not apply.
     */
    RankedApplicantsPage findMatches(String listingId, String companyId, String group, int page, int size);
}
