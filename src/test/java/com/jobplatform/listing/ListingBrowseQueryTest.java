package com.jobplatform.listing;

import com.jobplatform.model.Sector;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** The shape of the database query: filters in the database, stable order, bounded page. No database needed. */
class ListingBrowseQueryTest {

    static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    @Test
    void openStatusClosingTimeAndTrackAreFiltersInTheQueryItself() {
        Query q = ListingBrowseQuery.build(Sector.INTERNSHIP, null, null, 10, NOW);
        String where = q.getQueryObject().toString();
        assertTrue(where.contains("status=OPEN"), where);
        assertTrue(where.contains("openUntil"), "expired vacancies are excluded by the database");
        assertTrue(where.contains("sector=INTERNSHIP"), where);
    }

    @Test
    void theOrderIsNewestFirstWithTheIdAsTieBreakerSoPagesAreStable() {
        Query q = ListingBrowseQuery.build(null, null, null, 10, NOW);
        assertEquals(-1, q.getSortObject().getInteger("createdAt"));
        assertEquals(-1, q.getSortObject().getInteger("id") != null ? q.getSortObject().getInteger("id") : q.getSortObject().getInteger("_id"));
        assertTrue(q.getFieldsObject().containsKey("embedding"), "vectors are never loaded for a list");
    }

    @Test
    void aPageReadsOneExtraRowSoTheCallerKnowsWhetherThereIsMore() {
        assertEquals(11, ListingBrowseQuery.build(null, null, null, 10, NOW).getLimit());
        assertEquals(6, ListingBrowseQuery.build(null, null, null, 5, NOW).getLimit());
    }

    @Test
    void theCursorBecomesAKeysetConditionNotAnOffset() {
        Query q = ListingBrowseQuery.build(null, null, new ListingCursor(1_765_000_000_000L, "64b7f0a1c2d3e4f5a6b7c8d9"), 10, NOW);
        assertEquals(0, q.getSkip(), "no skip: cost does not grow with how far the person scrolled");
        String where = q.getQueryObject().toString();
        assertTrue(where.contains("createdAt") && where.contains("$lt"), where);
    }

    @Test
    void aSearchWordThatNamesASkillUsesTheIndexedSkillIds() {
        String where = ListingBrowseQuery.build(null, "JS", null, 10, NOW).getQueryObject().toString();
        assertTrue(where.contains("requiredSkillIds=javascript"), where);
    }

    @Test
    void otherSearchWordsUseTheTextIndex() {
        Query q = ListingBrowseQuery.build(null, "tester remote", null, 10, NOW);
        assertTrue(q.getQueryObject().toString().contains("$text"), q.getQueryObject().toString());
    }
}
