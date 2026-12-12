package com.jobplatform.listing;

import com.jobplatform.model.ListingStatus;

import java.time.Instant;

/**
 * THE rule for "is this vacancy open right now?". Browsing, recommendations, chat fit checks and applying all use it (the
 * database queries use the same condition: status = OPEN and openUntil > now), so a vacancy cannot be listed in one place and
 * refused in another.
 *
 * openUntil is the closing time stored on every listing (the deadline, or far in the future when there is none). A vacancy is
 * open strictly BEFORE that moment: at the closing time itself it is closed.
 */
public final class ListingRules {

    private ListingRules() {
    }

    public static boolean isOpen(ListingStatus status, Instant openUntil, Instant closesAt, Instant now) {
        if (status != ListingStatus.OPEN) return false;
        Instant until = openUntil != null ? openUntil : closesAt;
        return until == null || until.isAfter(now);
    }
}
