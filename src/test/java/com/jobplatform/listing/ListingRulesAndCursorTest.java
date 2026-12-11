package com.jobplatform.listing;

import com.jobplatform.exception.InvalidRequestException;
import com.jobplatform.model.ListingStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class ListingRulesAndCursorTest {

    static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    @Test
    void aVacancyIsOpenOnlyBeforeItsClosingTime() {
        assertTrue(ListingRules.isOpen(ListingStatus.OPEN, NOW.plusSeconds(1), null, NOW));
        assertFalse(ListingRules.isOpen(ListingStatus.OPEN, NOW, null, NOW), "at the closing time it is closed");
        assertFalse(ListingRules.isOpen(ListingStatus.OPEN, NOW.minusSeconds(1), null, NOW));
        assertTrue(ListingRules.isOpen(ListingStatus.OPEN, Instant.parse("9999-12-31T00:00:00Z"), null, NOW), "no deadline");
    }

    @Test
    void aClosedStatusIsClosedWhateverTheDeadlineSays() {
        assertFalse(ListingRules.isOpen(ListingStatus.CLOSED, NOW.plusSeconds(86_400), null, NOW));
        assertFalse(ListingRules.isOpen(null, NOW.plusSeconds(86_400), null, NOW));
    }

    @Test
    void anOlderListingWithOnlyAClosesAtStillHasItsDeadlineEnforced() {
        assertFalse(ListingRules.isOpen(ListingStatus.OPEN, null, NOW.minusSeconds(60), NOW));
        assertTrue(ListingRules.isOpen(ListingStatus.OPEN, null, NOW.plusSeconds(60), NOW));
        assertTrue(ListingRules.isOpen(ListingStatus.OPEN, null, null, NOW));
    }

    @Test
    void aCursorSurvivesTheRoundTrip() {
        ListingCursor c = new ListingCursor(1_765_000_000_123L, "64b7f0a1c2d3e4f5a6b7c8d9");
        ListingCursor back = ListingCursor.decode(c.encode());
        assertEquals(c, back);
        assertNull(ListingCursor.decode(null));
        assertNull(ListingCursor.decode("  "));
    }

    @Test
    void aTamperedCursorIsRejectedNotTrusted() {
        for (String bad : new String[]{"not-base64!!", "YWJj", java.util.Base64.getUrlEncoder().encodeToString("123|; drop".getBytes()),
                java.util.Base64.getUrlEncoder().encodeToString("abc|64b7f0a1c2d3e4f5a6b7c8d9".getBytes())}) {
            assertThrows(InvalidRequestException.class, () -> ListingCursor.decode(bad), bad);
        }
    }
}
