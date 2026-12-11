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

    /**
     * The status a recruiter should SEE. A stored CURRENT or NEEDS_REVIEW only holds while the score was calculated against the
     * vacancy's present criteria version and the present scoring version. Otherwise it is PENDING_REFRESH, whatever was stored, so a
     * late or missed update can never make an old score look current.
     */
    public static ScoreStatus effective(String stored, int scoreCriteriaVersion, int listingCriteriaVersion,
                                        int scoreScoringVersion, int currentScoringVersion) {
        ScoreStatus s = parse(stored);
        if ((s == CURRENT || s == NEEDS_REVIEW)
                && (scoreCriteriaVersion != listingCriteriaVersion || scoreScoringVersion != currentScoringVersion)) {
            return PENDING_REFRESH;
        }
        return s;
    }

    /** Unknown or missing values count as LEGACY: scored before CV evidence was recorded. */
    public static ScoreStatus parse(String stored) {
        if (stored == null) return LEGACY;
        try {
            return valueOf(stored);
        } catch (IllegalArgumentException e) {
            return LEGACY;
        }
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
