package com.jobplatform.matching;

import com.jobplatform.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VacancySearchServiceTest {

    @Mock VacancyRetriever retriever;
    MatchingProperties props = new MatchingProperties();
    VacancySearchService service;

    @BeforeEach
    void setUp() {
        service = new VacancySearchService(retriever, props);
    }

    private static SeekerProfile seeker(String country) {
        return SeekerProfile.builder().userId("s1")
                .skills(List.of("Postman", "Selenium")).skillIds(List.of("postman", "selenium"))
                .experience(List.of(Experience.builder().role("QA Tester").duration("2 years").description("API testing with Postman").build()))
                .country(country).build();
    }

    private static Listing.ListingBuilder qa(String id) {
        return Listing.builder().id(id).title("QA Engineer").companyName("Acme").sector(Sector.JOB).status(ListingStatus.OPEN)
                .requiredSkills(List.of("Postman", "Selenium")).requiredSkillIds(List.of("postman", "selenium"))
                .roleFamilyIds(List.of("qa-testing")).openUntil(Instant.now().plus(30, ChronoUnit.DAYS))
                .createdAt(Instant.parse("2026-11-01T00:00:00Z")).experienceRequired(true);
    }

    @Test
    void closedAndExpiredVacanciesNeverReachTheResultEvenIfTheQueryReturnsThem() {
        Listing closed = qa("closed").status(ListingStatus.CLOSED).build();
        Listing expired = qa("expired").openUntil(Instant.now().minusSeconds(60)).build();
        when(retriever.shortlist(any())).thenReturn(List.of(closed, expired, qa("open").build()));

        var r = service.search(seeker("Sri Lanka"), SearchFilters.none(), 0, 10);

        assertEquals("open", r.topMatch().id());
        assertEquals(0, r.items().size());
    }

    @Test
    void remoteOnlyKeepsOnlyConfirmedRemoteRolesAndChecksEligibility() {
        Listing remoteOpen = qa("remote").workMode(WorkMode.REMOTE).eligibleLocations(List.of()).build();
        Listing remoteGermany = qa("de").workMode(WorkMode.REMOTE).eligibleLocations(List.of("Germany")).build();
        Listing unknownMode = qa("unknown").workMode(null).build();
        Listing onSite = qa("onsite").workMode(WorkMode.ON_SITE).officeCountry("Sri Lanka").build();
        when(retriever.shortlist(any())).thenReturn(List.of(remoteOpen, remoteGermany, unknownMode, onSite));

        var r = service.search(seeker("Sri Lanka"), new SearchFilters(null, null, WorkMode.REMOTE, null), 0, 10);

        assertEquals("remote", r.topMatch().id());
        assertTrue(r.items().isEmpty(), "Germany-only remote, unknown mode and on-site are all excluded");
    }

    @Test
    void partTimeOnlyExcludesFullTimeAndUnstatedHours() {
        Listing part = qa("part").employmentType(EmploymentType.PART_TIME).build();
        Listing full = qa("full").employmentType(EmploymentType.FULL_TIME).build();
        Listing unstated = qa("unstated").build();
        when(retriever.shortlist(any())).thenReturn(List.of(part, full, unstated));

        var r = service.search(seeker("Sri Lanka"), new SearchFilters(null, EmploymentType.PART_TIME, null, null), 0, 10);

        assertEquals("part", r.topMatch().id());
        assertTrue(r.items().isEmpty());
    }

    @Test
    void onSiteInAnotherCountryIsExcludedAndMissingCountryIsMarkedNotChecked() {
        Listing abroad = qa("abroad").workMode(WorkMode.ON_SITE).officeCountry("Germany").build();
        Listing home = qa("home").workMode(WorkMode.HYBRID).officeCountry("Sri Lanka").build();
        when(retriever.shortlist(any())).thenReturn(List.of(abroad, home));
        assertEquals("home", service.search(seeker("Sri Lanka"), SearchFilters.none(), 0, 10).topMatch().id());

        var noCountry = service.search(seeker(null), SearchFilters.none(), 0, 10);
        assertEquals(LocationRules.Fit.UNKNOWN, noCountry.topMatch().locationFit());
        assertFalse(noCountry.notes().isEmpty());
    }

    @Test
    void vacancyWithoutRequiredSkillsSaysSoAndStillMatchesOnItsRole() {
        Listing none = qa("none").requiredSkills(List.of()).requiredSkillIds(List.of())
                .preferredSkills(List.of("Selenium")).preferredSkillIds(List.of("selenium")).build();
        when(retriever.shortlist(any())).thenReturn(List.of(none));

        var r = service.search(seeker("Sri Lanka"), SearchFilters.none(), 0, 10);

        assertTrue(r.topMatch().explanation().contains("No required skills listed"));
        assertTrue(r.topMatch().score() >= props.getMinScore());
    }

    @Test
    void orderIsStableAndPagesDoNotRepeatTheTopMatchOrEachOther() {
        List<Listing> all = new ArrayList<>();
        for (int i = 0; i < 25; i++) all.add(qa(String.format("L%02d", i)).build()); // identical scores, identical dates
        when(retriever.shortlist(any())).thenReturn(all);

        var p0 = service.search(seeker("Sri Lanka"), SearchFilters.none(), 0, 10);
        var p1 = service.search(seeker("Sri Lanka"), SearchFilters.none(), 1, 10);
        var p2 = service.search(seeker("Sri Lanka"), SearchFilters.none(), 2, 10);

        Set<String> seen = new HashSet<>();
        seen.add(p0.topMatch().id());
        for (var page : List.of(p0, p1, p2)) {
            for (var c : page.items()) assertTrue(seen.add(c.id()), "repeated " + c.id());
        }
        assertEquals(25, seen.size());
        assertEquals("L00", p0.topMatch().id(), "ties are broken by id");
        assertTrue(p0.hasMore());
        assertFalse(p2.hasMore());
        assertEquals(24, p0.totalItems());
    }

    @Test
    void emptyResultExplainsItselfAndNamesTheFilterThatWouldHelp() {
        when(retriever.shortlist(argThat(r -> r != null && r.filters().workMode() != null))).thenReturn(List.of());
        when(retriever.shortlist(argThat(r -> r != null && r.filters().workMode() == null))).thenReturn(List.of(qa("x").build()));

        var r = service.search(seeker("Sri Lanka"), new SearchFilters(null, null, WorkMode.REMOTE, null), 0, 10);

        assertNull(r.topMatch());
        assertEquals(List.of("workMode"), r.emptyState().activeFilters());
        assertTrue(r.emptyState().suggestions().get(0).contains("work mode"), r.emptyState().suggestions().toString());
    }

    @Test
    void emptyResultWithNoFiltersPointsToTheProfile() {
        when(retriever.shortlist(any())).thenReturn(List.of());
        var r = service.search(seeker("Sri Lanka"), SearchFilters.none(), 0, 10);
        assertTrue(r.emptyState().message().contains("profile"));
        assertTrue(r.emptyState().suggestions().isEmpty());
    }

    @Test
    void theRetrieverIsAskedForAtMostTheShortlistSizeAndNeverForVectors() {
        when(retriever.shortlist(any())).thenReturn(List.of());
        service.search(seeker("Sri Lanka"), SearchFilters.none(), 0, 10);
        ArgumentCaptor<VacancyRetriever.Request> sent = ArgumentCaptor.forClass(VacancyRetriever.Request.class);
        verify(retriever, atLeastOnce()).shortlist(sent.capture());
        assertEquals(props.getShortlistSize(), sent.getAllValues().get(0).limit());
        assertFalse(sent.getAllValues().get(0).includeEmbedding());
    }

    @Test
    void routineSearchHasNoAiDependencyAtAll() {
        Set<String> types = new HashSet<>();
        for (Field f : VacancySearchService.class.getDeclaredFields()) types.add(f.getType().getSimpleName());
        for (String t : types) {
            assertFalse(t.matches("(?i).*(llm|gemini|embedding|chat).*"), "AI dependency found: " + t);
        }
    }

    @Test
    void seekerPreferencesChangeTheOrderButNotTheScore() {
        Listing job = qa("job").sector(Sector.JOB).build();
        Listing intern = qa("intern").sector(Sector.INTERNSHIP).build();
        when(retriever.shortlist(any())).thenReturn(List.of(job, intern));
        SeekerProfile s = seeker("Sri Lanka");
        s.setPreferredSectors(List.of(Sector.INTERNSHIP));

        var r = service.search(s, SearchFilters.none(), 0, 10);

        assertEquals("intern", r.topMatch().id());
        assertEquals(r.topMatch().score(), r.items().get(0).score(), "same evidence, same score");
    }
}
