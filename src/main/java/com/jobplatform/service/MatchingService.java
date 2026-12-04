package com.jobplatform.service;

import com.jobplatform.dto.response.MatchedCandidateResponse;
import com.jobplatform.dto.response.PageResponse;

public interface MatchingService {

    /**
     * Ranks the applicants of one vacancy (rejected ones left out) by the match score stored on their application.
     * Only the company that owns the vacancy may call this; anyone else gets "not found".
     * It never scans seekers who did not apply. Order: score desc, applied time asc, id asc.
     */
    PageResponse<MatchedCandidateResponse> findMatches(String listingId, String companyId, int page, int size);
}
