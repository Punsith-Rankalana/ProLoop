package com.jobplatform.migration;

import java.time.Duration;
import java.time.Instant;

/**
 * Decides whether a CV attached to an OLD application can be trusted as the CV that was really submitted.
 *
 * Background: an earlier migration copied each seeker's current profile CV onto their old applications, which recorded no CV.
 * That could attach a file the seeker never sent. The data that can tell the difference is time:
 *   - A CV that was submitted must already have existed when the application was made. A file that is NEWER than the
 *     application cannot have been submitted with it, so the attachment is INCORRECT.
 *   - A file that is not newer is consistent with having been the CV on file at that time: VALID (kept).
 *   - Without a usable time (file missing, no application date, or a file time that a copy may have reset) nothing can be
 *     proven either way: AMBIGUOUS. Those are reported for a person to look at and are never changed automatically.
 */
public final class LegacyCvAttachmentRules {

    public enum Verdict { VALID, INCORRECT, AMBIGUOUS }

    /** Clock differences and slow uploads: a file within this margin after the application is not treated as proof. */
    static final Duration MARGIN = Duration.ofMinutes(5);

    private LegacyCvAttachmentRules() {
    }

    /**
     * @param appliedAt          when the application was made
     * @param fileModifiedAt     last-modified time of the stored CV file, or null if the file is missing
     * @param timesTrustedBefore file times at or after this moment may have been rewritten by the migration's own copy or by a
     *                           restore, so they prove nothing
     */
    public static Verdict classify(Instant appliedAt, Instant fileModifiedAt, Instant timesTrustedBefore) {
        if (appliedAt == null || fileModifiedAt == null) return Verdict.AMBIGUOUS;
        if (timesTrustedBefore != null && !fileModifiedAt.isBefore(timesTrustedBefore)) return Verdict.AMBIGUOUS;
        return fileModifiedAt.isAfter(appliedAt.plus(MARGIN)) ? Verdict.INCORRECT : Verdict.VALID;
    }
}
