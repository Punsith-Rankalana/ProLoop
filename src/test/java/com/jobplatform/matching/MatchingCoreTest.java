package com.jobplatform.matching;

import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.matching.MatchInputs.Vacancy;
import com.jobplatform.matching.MatchInputs.Weights;
import com.jobplatform.matching.ExperienceEvaluator.Status;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.model.WorkMode;
import com.jobplatform.skills.SkillRegistry;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class MatchingCoreTest {

    static final YearMonth NOW = YearMonth.of(2026, 12);

    private static Experience exp(String role, String duration, String desc) {
        return Experience.builder().role(role).organization("Acme").duration(duration).description(desc).build();
    }

    private static Vacancy qaVacancy(int years, boolean entryLevel, boolean required) {
        List<String> req = SkillRegistry.idsOf(List.of("Postman", "API Testing"));
        return new Vacancy("QA Engineer", req, Map.of(), SkillRegistry.idsOf(List.of("Selenium")), List.of("qa-testing"),
                List.of("Write test cases", "Report bugs"), years, required, entryLevel);
    }

    private static Candidate person(List<String> skills, List<Experience> exp, List<Project> projects, List<String> course) {
        return Candidate.of(SkillRegistry.idsOf(skills), exp, projects, course, 0);
    }

    // ── durations ────────────────────────────────────────────────────────────

    @Test
    void durationsAreReadOrLeftUnknown() {
        assertEquals(OptionalInt.of(27), DurationParser.months("2 years 3 months", NOW));
        assertEquals(OptionalInt.of(18), DurationParser.months("1.5 yrs", NOW));
        assertEquals(OptionalInt.of(26), DurationParser.months("Jan 2022 - Mar 2024", NOW));
        assertEquals(OptionalInt.of(24), DurationParser.months("2021 - 2023", NOW));
        assertEquals(OptionalInt.of(12), DurationParser.months("Dec 2025 - Present", NOW));
        assertEquals(OptionalInt.empty(), DurationParser.months("a while", NOW));
        assertEquals(OptionalInt.empty(), DurationParser.months("2024 - 2020", NOW));
    }

    // ── role-specific experience ─────────────────────────────────────────────

    @Test
    void twoYearsOfApiTestingWithPostmanCountsForAQaRoleUnderAnyTitle() {
        Candidate c = person(List.of("Postman"),
                List.of(exp("Freelancer", "2 years", "Tested REST APIs with Postman, wrote test cases and reported bugs")), List.of(), List.of());
        var r = ExperienceEvaluator.evaluate(c, qaVacancy(2, false, true), NOW);
        assertEquals(Status.MET, r.status());
        assertEquals(24, r.relevantMonths());
    }

    @Test
    void jobTitleAliasesAllCountAsTheSameRole() {
        for (String title : List.of("QA Engineer", "Software Tester", "API Tester")) {
            var r = ExperienceEvaluator.evaluate(person(List.of(), List.of(exp(title, "2 years", "")), List.of(), List.of()),
                    qaVacancy(2, false, true), NOW);
            assertEquals(Status.MET, r.status(), title);
        }
    }

    @Test
    void anExtraYearInCustomerSupportIsNotAThirdYearOfQa() {
        Candidate c = person(List.of(), List.of(
                exp("QA Tester", "2 years", "Manual testing"),
                exp("Customer Support Agent", "1 year", "Answered customer tickets")), List.of(), List.of());
        var r = ExperienceEvaluator.evaluate(c, qaVacancy(3, false, true), NOW);
        assertEquals(24, r.relevantMonths(), "only the QA year counts");
        assertEquals(Status.SHORT, r.status(), "dated and too short is a confirmed shortfall");
        assertEquals(1, r.unrelatedEntries());
    }

    @Test
    void noWorkHistoryOrUndatedWorkIsMissingEvidenceNotAGap() {
        var none = ExperienceEvaluator.evaluate(person(List.of("Postman"), List.of(), List.of(), List.of()), qaVacancy(2, false, true), NOW);
        assertEquals(Status.UNVERIFIED, none.status());
        var undated = ExperienceEvaluator.evaluate(person(List.of(), List.of(exp("QA Tester", "since forever", "")), List.of(), List.of()),
                qaVacancy(2, false, true), NOW);
        assertEquals(Status.UNVERIFIED, undated.status());
    }

    @Test
    void projectsAndCourseworkSatisfyEntryLevelRolesOnly() {
        Project p = Project.builder().title("API test suite").description("Postman collection testing a REST API").build();
        Candidate student = person(List.of(), List.of(), List.of(p), List.of());
        assertEquals(Status.MET_BY_PROJECTS, ExperienceEvaluator.evaluate(student, qaVacancy(1, true, true), NOW).status());
        assertEquals(Status.UNVERIFIED, ExperienceEvaluator.evaluate(student, qaVacancy(3, false, true), NOW).status());

        Candidate course = person(List.of(), List.of(), List.of(), List.of("Software Testing and API Testing"));
        assertEquals(Status.MET_BY_PROJECTS, ExperienceEvaluator.evaluate(course, qaVacancy(1, true, true), NOW).status());
    }

    // ── scoring ──────────────────────────────────────────────────────────────

    @Test
    void jobWithoutRequiredSkillsSaysSoAndScoresOnTheOtherComponents() {
        Vacancy v = new Vacancy("QA Intern", List.of(), Map.of(), SkillRegistry.idsOf(List.of("Selenium")), List.of("qa-testing"),
                List.of(), 0, true, true);
        var b = MatchCore.score(person(List.of("Selenium"), List.of(), List.of(), List.of()), v, Weights.defaults(), NOW);
        assertTrue(b.notes().contains("No required skills listed"));
        assertTrue(b.required().isEmpty());
        assertEquals(100, b.score(), "required component is left out, preferred is fully met");
    }

    @Test
    void requiredSkillsWithNoEvidenceAreNotShownRatherThanDenied() {
        var b = MatchCore.score(person(List.of("Postman"), List.of(), List.of(), List.of()), qaVacancy(0, false, true), Weights.defaults(), NOW);
        assertEquals(List.of("Postman"), b.supportedRequired());
        assertEquals(List.of("API Testing"), b.notShownRequired());
    }

    @Test
    void skillEvidenceInProjectsCounts() {
        Project p = Project.builder().title("Checkout tests").description("Wrote API testing scripts").build();
        var b = MatchCore.score(person(List.of("Postman"), List.of(), List.of(p), List.of()), qaVacancy(0, false, true), Weights.defaults(), NOW);
        assertTrue(b.notShownRequired().isEmpty());
        assertEquals("project", b.required().get(1).source());
    }

    @Test
    void unverifiableExperienceDoesNotLowerTheScoreButFlagsReview() {
        Candidate c = person(List.of("Postman", "API Testing"), List.of(), List.of(), List.of());
        var withMin = MatchCore.score(c, qaVacancy(3, false, true), Weights.defaults(), NOW);
        var noMin = MatchCore.score(c, qaVacancy(0, false, true), Weights.defaults(), NOW);
        assertEquals(noMin.score(), withMin.score());
        assertTrue(withMin.needsReview());
        assertFalse(noMin.needsReview());
    }

    @Test
    void preferredExperienceMattersLessThanRequiredExperience() {
        Candidate c = person(List.of("Postman", "API Testing"), List.of(exp("QA Tester", "1 year", "")), List.of(), List.of());
        int required = MatchCore.score(c, qaVacancy(2, false, true), Weights.defaults(), NOW).score();
        int preferred = MatchCore.score(c, qaVacancy(2, false, false), Weights.defaults(), NOW).score();
        assertTrue(preferred > required, "a shortfall on preferred experience costs less");
    }

    @Test
    void nothingToScoreAgainstGivesNoScore() {
        Vacancy empty = new Vacancy("Helper", List.of(), Map.of(), List.of(), List.of(), List.of(), 0, true, false);
        assertNull(MatchCore.score(person(List.of("Java"), List.of(), List.of(), List.of()), empty, Weights.defaults(), NOW).score());
    }

    // ── location and merging ─────────────────────────────────────────────────

    @Test
    void remoteEligibilityAndOnSiteLocationAreChecked() {
        assertEquals(LocationRules.Fit.ELIGIBLE, LocationRules.check(WorkMode.REMOTE, List.of(), null, "Sri Lanka"));
        assertEquals(LocationRules.Fit.ELIGIBLE, LocationRules.check(WorkMode.REMOTE, List.of("sri lanka", "India"), null, "Sri Lanka"));
        assertEquals(LocationRules.Fit.ELIGIBLE, LocationRules.check(WorkMode.REMOTE, List.of("Worldwide"), null, "Peru"));
        assertEquals(LocationRules.Fit.NOT_ELIGIBLE, LocationRules.check(WorkMode.REMOTE, List.of("Germany"), null, "Sri Lanka"));
        assertEquals(LocationRules.Fit.UNKNOWN, LocationRules.check(WorkMode.REMOTE, List.of("Germany"), null, null));
        assertEquals(LocationRules.Fit.NOT_ELIGIBLE, LocationRules.check(WorkMode.ON_SITE, List.of(), "Germany", "Sri Lanka"));
        assertEquals(LocationRules.Fit.ELIGIBLE, LocationRules.check(WorkMode.HYBRID, List.of(), "sri lanka", "Sri Lanka"));
        assertEquals(LocationRules.Fit.UNKNOWN, LocationRules.check(WorkMode.ON_SITE, List.of(), null, "Sri Lanka"));
    }

    @Test
    void roundRobinInterleavesDedupesAndNeverExceedsTheLimit() {
        var merged = RoundRobin.merge(List.of(List.of("a", "b", "c"), List.of("b", "d"), List.of("e")), 4, s -> s);
        assertEquals(List.of("a", "b", "e", "d"), merged);
        assertEquals(2, RoundRobin.merge(List.of(List.of("a", "b", "c")), 2, s -> s).size());
    }
}
