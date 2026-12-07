package com.jobplatform.exam;

import com.jobplatform.dto.request.QuestionRequest;
import com.jobplatform.exam.ExamDraftValidator.Q;
import com.jobplatform.exam.ExamDraftValidator.Rubric;
import com.jobplatform.model.Question;
import com.jobplatform.model.RubricCriterion;

import java.util.ArrayList;
import java.util.List;

/** Conversions between stored questions, request questions and the validator's plain records. */
public final class ExamMapping {

    private ExamMapping() {
    }

    /** Older exams have no type: they are multiple choice. */
    public static boolean isMultipleChoice(Question q) {
        return q.getType() == null || ExamDraftValidator.MCQ.equals(q.getType());
    }

    /** Older exams have no points: each question is worth 1. */
    public static int pointsOf(Question q) {
        return q.getPoints() == null ? 1 : q.getPoints();
    }

    public static Q toQ(Question q) {
        List<Rubric> rubric = new ArrayList<>();
        if (q.getRubric() != null) {
            for (RubricCriterion r : q.getRubric()) rubric.add(new Rubric(r.getCriterion(), r.getPoints()));
        }
        return new Q(isMultipleChoice(q) ? ExamDraftValidator.MCQ : ExamDraftValidator.OPEN, q.getText(),
                q.getOptions() == null ? List.of() : q.getOptions(), q.getCorrectOptionIndex(), pointsOf(q), rubric, q.getAnswerKey(), q.getSkill());
    }

    public static Question toQuestion(Q q) {
        boolean mc = ExamDraftValidator.MCQ.equals(q.type());
        List<RubricCriterion> rubric = new ArrayList<>();
        if (!mc) {
            for (Rubric r : q.rubric()) rubric.add(new RubricCriterion(r.criterion(), r.points()));
        }
        return Question.builder().type(q.type()).text(q.text()).options(mc ? new ArrayList<>(q.options()) : new ArrayList<>())
                .correctOptionIndex(mc ? q.correctIndex() : 0).points(q.points()).rubric(rubric)
                .answerKey(blankToNull(q.answerKey())).skill(blankToNull(q.skill())).build();
    }

    public static List<Q> toQs(List<Question> questions) {
        List<Q> out = new ArrayList<>();
        if (questions != null) for (Question q : questions) out.add(toQ(q));
        return out;
    }

    public static List<Question> toQuestions(List<Q> qs) {
        List<Question> out = new ArrayList<>();
        for (Q q : qs) out.add(toQuestion(q));
        return out;
    }

    /** A request question as a Q. Not judged: use ExamDraftValidator.problem for that. */
    public static Q fromRequest(QuestionRequest r) {
        List<String> options = new ArrayList<>();
        if (r.getOptions() != null) for (String o : r.getOptions()) if (o != null && !o.isBlank()) options.add(o.trim());
        String type = r.getType() == null || r.getType().isBlank() ? (options.isEmpty() ? ExamDraftValidator.OPEN : ExamDraftValidator.MCQ)
                : r.getType().trim().toUpperCase().replace('-', '_').replace(' ', '_');
        List<Rubric> rubric = new ArrayList<>();
        if (r.getRubric() != null) {
            for (QuestionRequest.RubricRequest x : r.getRubric()) {
                rubric.add(new Rubric(x.getCriterion() == null ? "" : x.getCriterion().trim(), x.getPoints()));
            }
        }
        int points = r.getPoints() != null ? r.getPoints()
                : (ExamDraftValidator.MCQ.equals(type) ? 1 : rubric.stream().mapToInt(Rubric::points).sum());
        return new Q(type, r.getText() == null ? "" : r.getText().trim(), options, r.getCorrectOptionIndex(), points, rubric,
                r.getAnswerKey(), r.getSkill());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
