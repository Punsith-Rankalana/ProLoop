package com.jobplatform.dto.response;

import com.jobplatform.model.ApplicationStatus;
import com.jobplatform.model.Sector;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * One applicant in the recruiter's ranking view.
 *
 * Only an applicant in the CURRENT ranking has a rank number and a matchScore. Everyone else (CV still being read, score being
 * recalculated, or an older profile-based score) has rank and matchScore null and a scoreStatus saying why. An older profile-based
 * number, when there is one, is in olderScore and must be shown as an older, not comparable figure. Review and shortlisting are
 * available for everyone.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MatchedCandidateResponse {
    private String applicationId;
    private ApplicationStatus status;
    private String userId;
    private String name;
    private List<String> skills;
    private int yearsOfExperience;
    private String githubLink;
    private List<Sector> preferredSectors;
    /** True when a CV is on record for this application. Download via /api/cv/application/{applicationId}. */
    private boolean hasCv;
    private Integer cvVersionNumber;

    /** Position in the current ranking (1 = best), or null when not ranked. */
    private Integer rank;
    private boolean ranked;
    /** CURRENT, NEEDS_REVIEW, PENDING_CV, PENDING_REFRESH or LEGACY. */
    private String scoreStatus;
    private Integer matchScore;
    private List<String> matchedSkills;
    private Integer olderScore;
    private int scoreCriteriaVersion;
    private int listingCriteriaVersion;
}
