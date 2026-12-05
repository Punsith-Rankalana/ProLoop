package com.jobplatform.cv;

/** How a recruiter should read an applicant's percentage. */
public enum ScoreStatus {
    /** Calculated from the submitted CV against the vacancy's current criteria. Comparable with other CURRENT scores. */
    CURRENT,
    /** The vacancy's criteria changed after this score was calculated. A refresh is queued; do not compare. */
    PENDING_REFRESH,
    /** The submitted CV is still being read. */
    PENDING_CV,
    /** Calculated, but the evidence is too thin to trust: a person should look. */
    NEEDS_REVIEW,
    /** Scored from the profile before CV versions existed. Not comparable with CV-based scores. */
    LEGACY;

    /** Scores of these statuses may be ranked against each other. */
    public boolean comparable() {
        return this == CURRENT || this == NEEDS_REVIEW;
    }

    public static ScoreStatus of(boolean analysisExists, int analysisCriteriaVersion, int listingCriteriaVersion,
                                 int analysisScoringVersion, int currentScoringVersion, boolean needsReview) {
        if (!analysisExists) return PENDING_CV;
        if (analysisCriteriaVersion != listingCriteriaVersion || analysisScoringVersion != currentScoringVersion) {
            return PENDING_REFRESH;
        }
        return needsReview ? NEEDS_REVIEW : CURRENT;
    }
}
