package com.jobplatform.listing;

import com.jobplatform.exception.InvalidRequestException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Position in the Listings page: the newest-first sort key (creation time and id). Keyset paging means a page never repeats or
 * skips a listing when new ones are posted meanwhile, and its cost does not grow with how far the person has scrolled.
 * The text is opaque to clients.
 */
public record ListingCursor(long createdAtMillis, String id) {

    public String encode() {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((createdAtMillis + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    public static ListingCursor decode(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            String raw = new String(Base64.getUrlDecoder().decode(text), StandardCharsets.UTF_8);
            int bar = raw.indexOf('|');
            if (bar < 1 || bar == raw.length() - 1) throw new IllegalArgumentException("shape");
            String id = raw.substring(bar + 1);
            if (!id.matches("[0-9a-fA-F]{24}")) throw new IllegalArgumentException("id");
            return new ListingCursor(Long.parseLong(raw.substring(0, bar)), id);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("That page link is not valid. Reload the list.");
        }
    }
}
