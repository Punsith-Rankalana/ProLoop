package com.jobplatform.matching;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.Listing;
import com.jobplatform.model.WorkMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Checks the SHAPE of every database lookup (limits, filters, sort, projection) without a database. */
@ExtendWith(MockitoExtension.class)
class VacancyRetrieverTest {

    @Mock MongoTemplate mongo;
    MatchingProperties props = new MatchingProperties();
    VacancyRetriever retriever;

    @BeforeEach
    void setUp() {
        retriever = new VacancyRetriever(mongo, props);
    }

    private static List<Listing> fake(String prefix, int n) {
        return IntStream.range(0, n).mapToObj(i -> Listing.builder().id(prefix + i).build()).toList();
    }

    private VacancyRetriever.Request request(SearchFilters f, String country, List<String> skills, List<String> roles) {
        return new VacancyRetriever.Request(skills, roles, null, f, country, false, props.getShortlistSize());
    }

    @Test
    void everyLookupIsBoundedAndStartsFromOpenNotExpiredVacancies() {
        var probes = retriever.probes(request(SearchFilters.none(), null,
                List.of("java", "selenium", "postman"), List.of("qa-testing")), 200, Instant.now());

        assertFalse(probes.isEmpty());
        for (Query q : probes) {
            assertTrue(q.getLimit() > 0, "no unbounded lookup");
            String where = q.getQueryObject().toString();
            assertTrue(where.contains("status=OPEN"), where);
            assertTrue(where.contains("openUntil"), "expired vacancies are filtered in the query");
            assertTrue(where.contains("sector"), "only real vacancy sectors");
        }
    }

    @Test
    void skillAndRoleLookupsUseTheIndexedArraysAndNewestFirstSort() {
        var probes = retriever.probes(request(SearchFilters.none(), null, List.of("selenium"), List.of("qa-testing")), 200, Instant.now());
        Query skill = probes.get(0), role = probes.get(1);
        assertTrue(skill.getQueryObject().toString().contains("requiredSkillIds=selenium"));
        assertTrue(role.getQueryObject().toString().contains("roleFamilyIds=qa-testing"));
        assertEquals(-1, skill.getSortObject().getInteger("createdAt"), "matches index requiredSkillIds+status+createdAt");
        assertTrue(skill.getFieldsObject().containsKey("embedding"), "vectors are not loaded for ranking");
    }

    @Test
    void numberOfLookupsIsCappedNoMatterHowManySkillsTheSeekerHas() {
        List<String> many = IntStream.range(0, 60).mapToObj(i -> "skill" + i).toList();
        var probes = retriever.probes(request(SearchFilters.none(), null, many, List.of("a", "b", "c", "d", "e")), 200, Instant.now());
        assertTrue(probes.size() <= props.getMaxSkillProbes() + props.getMaxRoleProbes() + 1, "probes: " + probes.size());
        int worstCaseRead = probes.stream().mapToInt(Query::getLimit).sum();
        assertTrue(worstCaseRead <= 2 * 200 + 3 * 20, "reads per request stay near 2x the shortlist, got " + worstCaseRead);
    }

    @Test
    void shortlistNeverExceedsTheConfiguredSizeBeforeReranking() {
        when(mongo.find(any(Query.class), eq(Listing.class))).thenAnswer(i -> new ArrayList<>(fake("x" + System.nanoTime(), 150)));
        props.setShortlistSize(50);

        List<Listing> out = retriever.shortlist(request(SearchFilters.none(), null, List.of("java", "sql", "git"), List.of("backend-dev")));

        assertEquals(50, out.size());
        ArgumentCaptor<Query> sent = ArgumentCaptor.forClass(Query.class);
        verify(mongo, atLeastOnce()).find(sent.capture(), eq(Listing.class));
        sent.getAllValues().forEach(q -> assertTrue(q.getLimit() > 0));
    }

    @Test
    void callerCannotAskForMoreThanTheConfiguredCeiling() {
        when(mongo.find(any(Query.class), eq(Listing.class))).thenAnswer(i -> new ArrayList<>(fake("y" + System.nanoTime(), 500)));
        var r = new VacancyRetriever.Request(List.of("java"), List.of(), null, SearchFilters.none(), null, false, 100000);
        assertTrue(retriever.shortlist(r).size() <= props.getShortlistSize());
    }

    @Test
    void explicitFiltersBecomeHardConditionsInTheQuery() {
        var f = new SearchFilters(null, EmploymentType.PART_TIME, WorkMode.REMOTE, null);
        String where = retriever.probes(request(f, null, List.of("java"), List.of()), 200, Instant.now()).get(0).getQueryObject().toString();
        assertTrue(where.contains("employmentType=PART_TIME"), where);
        assertTrue(where.contains("workMode=REMOTE"), where);
    }

    @Test
    void knownCountryAddsTheRemoteAndOnSiteLocationRule() {
        String where = retriever.probes(request(SearchFilters.none(), "Sri Lanka", List.of("java"), List.of()), 200, Instant.now())
                .get(0).getQueryObject().toString();
        assertTrue(where.contains("eligibleLocations"), where);
        assertTrue(where.contains("officeCountry"), where);
    }

    @Test
    void seekerWithNothingOnTheProfileStillGetsOneBoundedRecencyLookup() {
        var probes = retriever.probes(request(SearchFilters.none(), null, List.of(), List.of()), 200, Instant.now());
        assertEquals(1, probes.size());
        assertEquals(200, probes.get(0).getLimit());
    }
}
