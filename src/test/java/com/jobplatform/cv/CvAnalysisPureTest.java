package com.jobplatform.cv;

import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.matching.MatchInputs.Vacancy;
import com.jobplatform.matching.MatchInputs.Weights;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.skills.SkillRegistry;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.time.YearMonth;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class CvAnalysisPureTest {

    static final YearMonth NOW = YearMonth.of(2026, 12);
    static final String CV = """
            Sam Perera
            Skills: Postman, Selenium, SQL
            QA Tester at Acme (Jan 2023 - Jan 2025)
            Tested REST APIs with Postman and wrote test cases. I excel in teamwork and love to go the extra mile.
            Project: Checkout test suite - Selenium tests for a web shop
            Coursework: Software Testing
            """;

    private static Vacancy qa(int years) {
        return new Vacancy("QA Engineer", SkillRegistry.idsOf(List.of("Postman", "Jira")), Map.of(),
                SkillRegistry.idsOf(List.of("Selenium")), List.of("qa-testing"), List.of(), years, true, false);
    }

    // ── scanner ──────────────────────────────────────────────────────────────

    @Test
    void scannerFindsRegisteredSkillsWithTheSentenceTheyAppearedIn() {
        var scan = CvSkillScanner.scan(CV);
        assertTrue(scan.skillIds().containsAll(List.of("postman", "selenium", "sql")));
        assertTrue(scan.excerpts().get("postman").contains("Postman"));
        assertTrue(scan.excerpts().get("postman").length() <= 200);
    }

    @Test
    void everydayWordsAreNotMistakenForSkills() {
        var scan = CvSkillScanner.scan("I excel in teamwork. We go to market. Swift response times. Spring 2023 internship.");
        assertTrue(scan.skillIds().isEmpty(), scan.skillIds().toString());
    }

    // ── extraction validation ────────────────────────────────────────────────

    @Test
    void validatorKeepsWhatTheCvSupportsAndDropsInventions() {
        Map<String, Object> raw = Map.of(
                "skills", List.of("Postman", "Kubernetes", "Go"),
                "roles", List.of(
                        Map.of("role", "QA Tester", "organization", "Acme", "duration", "Jan 2023 - Jan 2025", "description", "Tested REST APIs with Postman"),
                        Map.of("role", "Chief Technology Officer", "duration", "10 years")),
                "projects", List.of(Map.of("title", "Checkout test suite", "description", "Selenium tests for a web shop"),
                        Map.of("title", "Moon base", "description", "rockets")),
                "coursework", List.of("Software Testing", "Astrophysics"));

        var v = CvExtractionValidator.validate(raw, CV, NOW);

        assertEquals(List.of("Postman"), v.skills(), "Kubernetes is not in the CV; Go is only prose");
        assertEquals(1, v.experience().size());
        assertEquals("QA Tester", v.experience().get(0).getRole());
        assertEquals(1, v.projects().size());
        assertEquals(List.of("Software Testing"), v.coursework());
        assertTrue(v.uncertainFields().isEmpty());
    }

    @Test
    void unreadableDatesAreMarkedUncertainNotGuessed() {
        var v = CvExtractionValidator.validate(Map.of("roles", List.of(
                Map.of("role", "QA Tester", "duration", "a good while"))), CV, NOW);
        assertNull(v.experience().get(0).getDuration());
        assertTrue(v.uncertainFields().contains("experienceDates"));
    }

    @Test
    void garbageGivesAnEmptyResultNotAnException() {
        assertTrue(CvExtractionValidator.validate(null, CV, NOW).skills().isEmpty());
        assertTrue(CvExtractionValidator.validate(Map.of("skills", "nope", "roles", 5), CV, NOW).experience().isEmpty());
        assertTrue(CvExtractionValidator.validate(Map.of(), CV, NOW).uncertainFields().contains("workHistory"));
    }

    // ── analysis ─────────────────────────────────────────────────────────────

    private static Candidate sam() {
        return Candidate.of(SkillRegistry.idsOf(List.of("Postman", "SQL")),
                List.of(Experience.builder().role("QA Tester").organization("Acme").duration("Jan 2023 - Jan 2025")
                        .description("Tested REST APIs with Postman and wrote test cases").build()),
                List.of(Project.builder().title("Checkout test suite").description("Selenium tests for a web shop").build()),
                List.of("Software Testing"), 0);
    }

    @Test
    void analysisShowsMatchedRequirementsWithSupportingExcerptsAndWhatIsNotShown() {
        var r = AnalysisBuilder.build(sam(), qa(2), Weights.defaults(), NOW, Map.of(), AnalysisBuilder.Quality.full());

        var postman = r.requirements().stream().filter(x -> x.label().equals("Postman")).findFirst().orElseThrow();
        assertEquals("SUPPORTED", postman.status());
        assertTrue(postman.excerpt().contains("Postman"));
        var jira = r.requirements().stream().filter(x -> x.label().equals("Jira")).findFirst().orElseThrow();
        assertEquals("NOT_SHOWN", jira.status());
        assertNull(jira.excerpt());
        var selenium = r.requirements().stream().filter(x -> x.label().equals("Selenium")).findFirst().orElseThrow();
        assertFalse(selenium.required());
        assertEquals("project", selenium.source());
        assertEquals(24, r.experience().relevantMonths());
        assertEquals("READY", r.status());
        assertNotNull(r.percent());
    }

    @Test
    void unreadableCvHasNoPercentAndNeedsReview() {
        var r = AnalysisBuilder.build(Candidate.of(List.of(), List.of(), List.of(), List.of(), 0), qa(0), Weights.defaults(), NOW,
                Map.of(), new AnalysisBuilder.Quality(false, false));
        assertNull(r.percent());
        assertEquals("NEEDS_REVIEW", r.status());
    }

    @Test
    void skillsOnlyReadingOfAnUploadAndEmptyEvidenceAreFlaggedForReview() {
        var basic = AnalysisBuilder.build(sam(), qa(0), Weights.defaults(), NOW, Map.of(), new AnalysisBuilder.Quality(true, false));
        assertEquals("NEEDS_REVIEW", basic.status());
        assertNotNull(basic.percent(), "a score is still shown, labelled for review");

        var empty = AnalysisBuilder.build(Candidate.of(List.of(), List.of(), List.of(), List.of(), 0), qa(0), Weights.defaults(), NOW, Map.of(), AnalysisBuilder.Quality.full());
        assertEquals("NEEDS_REVIEW", empty.status());
    }

    @Test
    void scoringInputsCarryNoPersonalAttributes() {
        Set<String> names = new HashSet<>();
        for (RecordComponent rc : Candidate.class.getRecordComponents()) names.add(rc.getName());
        assertEquals(Set.of("skillIds", "experience", "projects", "coursework", "statedTotalYears"), names);
        for (RecordComponent rc : Vacancy.class.getRecordComponents()) {
            assertFalse(rc.getName().toLowerCase().matches(".*(name|age|photo|gender|birth|nationality).*"), rc.getName());
        }
    }

    @Test
    void sameEvidenceSameScoreEverySingleTime() {
        Integer first = AnalysisBuilder.build(sam(), qa(2), Weights.defaults(), NOW, Map.of(), AnalysisBuilder.Quality.full()).percent();
        for (int i = 0; i < 5; i++) {
            assertEquals(first, AnalysisBuilder.build(sam(), qa(2), Weights.defaults(), NOW, Map.of(), AnalysisBuilder.Quality.full()).percent());
        }
    }

    // ── score status ─────────────────────────────────────────────────────────

    @Test
    void scoresFromDifferentCriteriaAreNotPresentedAsComparable() {
        int v = AnalysisBuilder.SCORING_VERSION;
        assertEquals(ScoreStatus.CURRENT, ScoreStatus.of(true, 1, 1, v, v, false));
        assertEquals(ScoreStatus.NEEDS_REVIEW, ScoreStatus.of(true, 1, 1, v, v, true));
        assertEquals(ScoreStatus.PENDING_REFRESH, ScoreStatus.of(true, 1, 2, v, v, false), "listing criteria changed");
        assertEquals(ScoreStatus.PENDING_REFRESH, ScoreStatus.of(true, 1, 1, v - 1, v, false), "older scoring version");
        assertEquals(ScoreStatus.PENDING_CV, ScoreStatus.of(false, 0, 1, 0, v, false));
        assertFalse(ScoreStatus.PENDING_REFRESH.comparable());
        assertFalse(ScoreStatus.LEGACY.comparable());
        assertTrue(ScoreStatus.CURRENT.comparable());
    }

    @Test
    void theStatusShownComesFromTheVersionsNotJustTheStoredWord() {
        int v = AnalysisBuilder.SCORING_VERSION;
        assertEquals(ScoreStatus.CURRENT, ScoreStatus.effective("CURRENT", 2, 2, v, v));
        assertEquals(ScoreStatus.PENDING_REFRESH, ScoreStatus.effective("CURRENT", 1, 2, v, v), "criteria changed since it was calculated");
        assertEquals(ScoreStatus.PENDING_REFRESH, ScoreStatus.effective("NEEDS_REVIEW", 2, 2, 0, v), "never stamped with this scoring version");
        assertEquals(ScoreStatus.PENDING_CV, ScoreStatus.effective("PENDING_CV", 1, 2, v, v));
        assertEquals(ScoreStatus.LEGACY, ScoreStatus.effective("LEGACY", 0, 2, 0, v));
        assertEquals(ScoreStatus.LEGACY, ScoreStatus.effective(null, 0, 2, 0, v), "no status at all means scored before CVs were recorded");
        assertEquals(ScoreStatus.LEGACY, ScoreStatus.effective("SOMETHING_ELSE", 2, 2, v, v));
    }
}
