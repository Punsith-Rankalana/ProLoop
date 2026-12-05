package com.jobplatform.dto.response;

import com.jobplatform.cv.AnalysisBuilder;

import java.time.Instant;
import java.util.List;

/**
 * What a recruiter sees for one applicant's submitted CV. Contains no name, photo, age or contact details.
 *
 * @param scoreStatus CURRENT, PENDING_REFRESH, PENDING_CV, NEEDS_REVIEW or LEGACY. Only CURRENT and NEEDS_REVIEW
 *                    percentages are comparable with each other.
 * @param percent     criteria match percentage, null when not available
 * @param message     plain-language note when there is nothing to show yet
 */
public record EvidenceResponse(String applicationId, String scoreStatus, Integer percent, String status,
                               List<String> reviewReasons, List<AnalysisBuilder.Requirement> requirements,
                               AnalysisBuilder.ExperienceSummary experience, List<String> notes,
                               int analysisCriteriaVersion, int listingCriteriaVersion, Integer cvVersionNumber,
                               String cvSource, Instant computedAt, String message) {
}
