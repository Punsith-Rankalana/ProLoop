package com.jobplatform.chat;

import com.jobplatform.chat.Intent.Kind;
import com.jobplatform.matching.MatchCore;
import com.jobplatform.matching.MatchInputs;
import com.jobplatform.matching.SearchFilters;
import com.jobplatform.model.*;
import com.jobplatform.skills.SkillRegistry;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ChatRulesTest {

    // ── common messages need no AI ───────────────────────────────────────────

    @Test
    void whatJobsOrInternshipsMatchMeAsksForBothTracks() {
        Intent i = IntentRules.parse("What jobs or internships match me?");
        assertEquals(Kind.FIND, i.kind());
        assertNull(i.sector(), "both tracks, so no track filter");
    }

    @Test
    void findInternshipsFiltersToInternships() {
        Intent i = IntentRules.parse("Find internships");
        assertEquals(Kind.FIND, i.kind());
        assertEquals(Sector.INTERNSHIP, i.sector());
    }

    @Test
    void followUpsChangeOneFilterAndKeepTheRest() {
        SearchFilters f = SearchFilters.none();
        f = IntentRules.parse("remote only").applyTo(f);
        assertEquals(WorkMode.REMOTE, f.workMode());

        Intent partTime = IntentRules.parse("show me part-time roles");
        assertEquals(EmploymentType.PART_TIME, partTime.employmentType());
        f = partTime.applyTo(f);
        assertEquals(WorkMode.REMOTE, f.workMode(), "remote is kept");
        assertEquals(EmploymentType.PART_TIME, f.employmentType());

        f = IntentRules.parse("what about internships?").applyTo(f);
        assertEquals(Sector.INTERNSHIP, f.sector());
        assertEquals(WorkMode.REMOTE, f.workMode());
        assertEquals(EmploymentType.PART_TIME, f.employmentType());
    }

    @Test
    void clearingFiltersStartsOver() {
        SearchFilters f = new SearchFilters(Sector.JOB, EmploymentType.PART_TIME, WorkMode.REMOTE, null);
        assertEquals(SearchFilters.none(), IntentRules.parse("clear filters").applyTo(f));
        SearchFilters again = IntentRules.parse("clear filters and show hybrid roles").applyTo(f);
        assertEquals(new SearchFilters(null, null, WorkMode.HYBRID, null), again);
    }

    @Test
    void bareFilterWordsRefineTheLastSearch() {
        assertEquals(Kind.REFINE, IntentRules.parse("remote only").kind());
        assertEquals(Kind.REFINE, IntentRules.parse("part time please").kind());
    }

    @Test
    void improveAndFitQuestionsAreRecognisedAndIgnoreFilterWords() {
        assertEquals(Kind.IMPROVE, IntentRules.parse("What should I improve for this job?").kind());
        assertEquals(Kind.CHECK_FIT, IntentRules.parse("Check my fit").kind());
        Intent i = IntentRules.parse("check my fit for the second one");
        assertEquals(Kind.CHECK_FIT, i.kind());
        assertEquals(2, i.ordinal());
        assertFalse(IntentRules.parse("what should I improve for the remote role").changesFilters());
    }

    @Test
    void pickingFromTheLastResults() {
        Intent i = IntentRules.parse("the third one");
        assertEquals(Kind.SELECT, i.kind());
        assertEquals(3, i.ordinal());
    }

    @Test
    void greetingsGetHelpAndNonsenseIsLeftForTheOneAllowedAiCall() {
        assertEquals(Kind.HELP, IntentRules.parse("hello").kind());
        assertEquals(Kind.UNKNOWN, IntentRules.parse("is my cousin's startup any good, he says equity is huge").kind());
    }

    // ── model answers are validated ──────────────────────────────────────────

    @Test
    void aiIntentIsValidatedAgainstWhitelists() {
        Intent v = IntentValidator.fromMap(Map.of("intent", "find_internships", "workMode", "remote",
                "employmentType", "SOMETIMES", "category", "qa_testing"));
        assertEquals(Kind.FIND, v.kind());
        assertEquals(Sector.INTERNSHIP, v.sector());
        assertEquals(WorkMode.REMOTE, v.workMode());
        assertNull(v.employmentType(), "unknown value ignored");
        assertEquals(JobCategory.QA_TESTING, v.category());
    }

    @Test
    void aiIntentForFitQuestionsCannotSmuggleInFiltersOrGarbage() {
        Intent v = IntentValidator.fromMap(Map.of("intent", "CHECK_FIT", "workMode", "REMOTE", "clearFilters", true));
        assertEquals(Kind.CHECK_FIT, v.kind());
        assertFalse(v.changesFilters());
        assertEquals(Kind.UNKNOWN, IntentValidator.fromMap(Map.of("intent", "DROP TABLE")).kind());
        assertEquals(Kind.UNKNOWN, IntentValidator.fromMap(null).kind());
    }

    // ── practical advice ─────────────────────────────────────────────────────

    @Test
    void preferredSkillAdviceMatchesTheSpecExample() {
        String a = SkillAdvice.advice("selenium", "Selenium", false);
        assertTrue(a.startsWith("This role prefers Selenium."), a);
        assertTrue(a.contains("If you've used it, add a project"), a);
        assertTrue(a.contains("login test covering valid and invalid credentials"), a);
    }

    @Test
    void unknownSkillsStillGetUsefulGenericAdvice() {
        String a = SkillAdvice.advice("zigcompiler", "Zig", true);
        assertTrue(a.startsWith("This role requires Zig."), a);
        assertTrue(a.contains("build a small project that uses Zig"), a);
    }

    @Test
    void fitReportSeparatesSupportedRequiredAttentionAndStrengthening() {
        MatchInputs.Vacancy v = new MatchInputs.Vacancy("QA Intern",
                SkillRegistry.idsOf(List.of("Postman", "Jira")), Map.of(), SkillRegistry.idsOf(List.of("Selenium")),
                List.of("qa-testing"), List.of(), 0, true, true);
        MatchInputs.Candidate c = MatchInputs.Candidate.of(SkillRegistry.idsOf(List.of("Postman")), List.of(), List.of(), List.of(), 0);

        FitAdvisor.FitReport r = FitAdvisor.report("QA Intern", MatchCore.score(c, v, MatchInputs.Weights.defaults(), YearMonth.of(2026, 12)), "profile");

        assertEquals("Postman", r.supported().get(0).label());
        assertEquals("on your skills list", r.supported().get(0).detail());
        assertEquals(1, r.needsAttention().size());
        assertTrue(r.needsAttention().get(0).detail().startsWith("This role requires Jira."));
        assertTrue(r.couldStrengthen().get(0).detail().startsWith("This role prefers Selenium."));
        assertEquals("profile", r.source());
    }

    @Test
    void unverifiedExperienceTellsThePersonToAddDates() {
        MatchInputs.Vacancy v = new MatchInputs.Vacancy("QA Engineer", SkillRegistry.idsOf(List.of("Postman")), Map.of(), List.of(),
                List.of("qa-testing"), List.of(), 2, true, false);
        MatchInputs.Candidate c = MatchInputs.Candidate.of(SkillRegistry.idsOf(List.of("Postman")), List.of(), List.of(), List.of(), 0);
        FitAdvisor.FitReport r = FitAdvisor.report("QA Engineer", MatchCore.score(c, v, MatchInputs.Weights.defaults(), YearMonth.of(2026, 12)), "profile");
        assertTrue(r.experience().get(0).contains("Add start and end dates"), r.experience().toString());
        assertTrue(r.needsReview());
    }
}
