package com.jobplatform.exam;

import com.jobplatform.exam.ExamDraftValidator.Q;
import com.jobplatform.exam.ExamDraftValidator.Rubric;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ExamRulesTest {

    private static Map<String, Object> mcq(String text, int correct) {
        return Map.of("type", "MULTIPLE_CHOICE", "text", text, "options", List.of("A", "B", "C", "D"), "correctOptionIndex", correct, "points", 2);
    }

    private static Map<String, Object> open(String text, int points, List<Map<String, Object>> rubric) {
        return Map.of("type", "OPEN_ENDED", "text", text, "points", points, "rubric", rubric, "answerKey", "A complete answer lists steps and expected results.");
    }

    private static Map<String, Object> crit(String c, int p) {
        return Map.of("criterion", c, "points", p);
    }

    // ── planning ─────────────────────────────────────────────────────────────

    @Test
    void questionTypesAreSplitSensibly() {
        assertEquals(new ExamDraftValidator.Plan(6, 4), ExamDraftValidator.plan(10, List.of("MULTIPLE_CHOICE", "OPEN_ENDED")));
        assertEquals(new ExamDraftValidator.Plan(0, 5), ExamDraftValidator.plan(5, List.of("OPEN_ENDED")));
        assertEquals(new ExamDraftValidator.Plan(8, 0), ExamDraftValidator.plan(8, List.of("MULTIPLE_CHOICE")));
        assertEquals(new ExamDraftValidator.Plan(1, 0), ExamDraftValidator.plan(1, List.of("MULTIPLE_CHOICE", "OPEN_ENDED")));
        assertEquals(20, ExamDraftValidator.plan(500, List.of()).multipleChoice(), "capped");
    }

    // ── model output: keep the good, drop the bad, say why ───────────────────

    @Test
    void goodQuestionsPassAndBadOnesAreDroppedWithAReason() {
        List<Object> raw = new ArrayList<>();
        raw.add(mcq("What does an API test check?", 1));
        raw.add(Map.of("type", "MULTIPLE_CHOICE", "text", "Broken key", "options", List.of("A", "B"), "correctOptionIndex", 7));
        raw.add(Map.of("type", "MULTIPLE_CHOICE", "text", "Twin options", "options", List.of("Same", "same"), "correctOptionIndex", 0));
        raw.add(open("Write 3 test cases for a login page.", 6, List.of(crit("Valid login case", 2), crit("Invalid credentials case", 2), crit("Clear steps and expected results", 2))));
        raw.add("not an object");

        var v = ExamDraftValidator.fromModel(raw, 10);

        assertEquals(2, v.questions().size());
        assertEquals(3, v.problems().size());
        assertTrue(v.problems().get(0).contains("Question 2"));
    }

    @Test
    void anOpenQuestionsPointsAreRepairedToMatchItsRubricButAMissingRubricIsRejected() {
        var fixed = ExamDraftValidator.fromModel(List.of(open("Draft a bug report.", 10, List.of(crit("Steps to reproduce", 3), crit("Expected vs actual", 3)))), 5);
        assertEquals(6, fixed.questions().get(0).points());

        var rejected = ExamDraftValidator.fromModel(List.of(open("Draft a bug report.", 5, List.of())), 5);
        assertTrue(rejected.questions().isEmpty());
        assertTrue(rejected.problems().get(0).contains("rubric"));
    }

    @Test
    void duplicatesAreRemovedAndTheCountIsCapped() {
        List<Object> raw = new ArrayList<>();
        raw.add(mcq("Same question?", 0));
        raw.add(mcq("same   question?", 1));
        for (int i = 0; i < 30; i++) raw.add(mcq("Question number " + i, 0));
        var v = ExamDraftValidator.fromModel(raw, 5);
        assertEquals(5, v.questions().size());
        assertTrue(v.problems().stream().anyMatch(p -> p.contains("duplicate")));
    }

    @Test
    void garbageNeverThrows() {
        assertTrue(ExamDraftValidator.fromModel("nope", 5).questions().isEmpty());
        assertTrue(ExamDraftValidator.fromModel(null, 5).questions().isEmpty());
        assertTrue(ExamDraftValidator.fromModel(List.of(Map.of()), 5).questions().isEmpty());
    }

    // ── strict: what a recruiter must fix before approving ───────────────────

    @Test
    void approvalChecksReportNumberedProblems() {
        Q good = ExamDraftValidator.normalise(mcq("Fine?", 0));
        Q noKey = new Q("MULTIPLE_CHOICE", "No key", List.of("A", "B"), 5, 1, List.of(), null, null);
        Q badRubric = new Q("OPEN_ENDED", "Explain", List.of(), -1, 5, List.of(new Rubric("Clarity", 2)), null, null);

        var problems = ExamDraftValidator.problemsOf(List.of(good, noKey, badRubric));

        assertEquals(2, problems.size());
        assertTrue(problems.get(0).startsWith("Question 2"));
        assertTrue(problems.get(1).contains("must add up"));
        assertTrue(ExamDraftValidator.problemsOf(List.of(good)).isEmpty());
        assertFalse(ExamDraftValidator.problemsOf(List.of()).isEmpty());
    }

    // ── grading ──────────────────────────────────────────────────────────────

    @Test
    void anAllMultipleChoiceExamScoresExactlyAsBefore() {
        var specs = List.of(new ExamScoring.Spec(true, 1, 0), new ExamScoring.Spec(true, 1, 2), new ExamScoring.Spec(true, 1, 1));
        var r = ExamScoring.grade(specs, Arrays.asList(0, 2, 0));
        assertEquals(2, r.correctCount());
        assertEquals(67, r.percent());
        assertFalse(r.needsReview());
    }

    @Test
    void openAnswersAreProvisionalUntilAPersonReviewsThem() {
        var specs = List.of(new ExamScoring.Spec(true, 2, 1), new ExamScoring.Spec(false, 6, 0));
        var r = ExamScoring.grade(specs, Arrays.asList(1, null));
        assertEquals(2, r.autoPoints());
        assertEquals(8, r.totalMax());
        assertEquals(25, r.percent(), "open points count as zero until reviewed");
        assertTrue(r.needsReview());
        assertEquals(100, ExamScoring.percent(8, r.totalMax()), "after review the earned points are added");
    }

    @Test
    void missingOrShortAnswerListsAreHandled() {
        var specs = List.of(new ExamScoring.Spec(true, 1, 0), new ExamScoring.Spec(true, 1, 0));
        assertEquals(0, ExamScoring.grade(specs, null).percent());
        assertEquals(50, ExamScoring.grade(specs, List.of(0)).percent());
    }

    @Test
    void reviewStatusFollowsHowManyOpenQuestionsAreMarked() {
        assertEquals("NONE", ExamScoring.reviewStatus(0, 0));
        assertEquals("PENDING", ExamScoring.reviewStatus(2, 0));
        assertEquals("PARTIAL", ExamScoring.reviewStatus(2, 1));
        assertEquals("REVIEWED", ExamScoring.reviewStatus(2, 2));
    }
}
