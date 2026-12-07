package com.jobplatform.exam;

import java.util.List;

/**
 * Marks an attempt. Multiple-choice answers are graded automatically (so an exam of only multiple choice scores exactly as
 * before: correct / total). Open-ended answers carry points that only a person can award from the rubric, so until they are
 * reviewed the percentage is PROVISIONAL (those points count as zero) and the attempt says it needs review.
 */
public final class ExamScoring {

    public static final String NONE = "NONE";
    public static final String PENDING = "PENDING";
    public static final String PARTIAL = "PARTIAL";
    public static final String REVIEWED = "REVIEWED";

    private ExamScoring() {
    }

    /** @param multipleChoice false for open-ended; @param correctIndex ignored for open-ended */
    public record Spec(boolean multipleChoice, int points, int correctIndex) {
    }

    public record Result(int autoPoints, int autoMax, int openMax, int totalMax, int correctCount, int multipleChoiceCount,
                         int percent, boolean needsReview) {
    }

    public static Result grade(List<Spec> specs, List<Integer> answers) {
        int autoPoints = 0, autoMax = 0, openMax = 0, correct = 0, mcCount = 0;
        for (int i = 0; i < specs.size(); i++) {
            Spec s = specs.get(i);
            if (s.multipleChoice()) {
                mcCount++;
                autoMax += s.points();
                Integer a = answers != null && i < answers.size() ? answers.get(i) : null;
                if (a != null && a == s.correctIndex()) {
                    autoPoints += s.points();
                    correct++;
                }
            } else {
                openMax += s.points();
            }
        }
        int total = autoMax + openMax;
        return new Result(autoPoints, autoMax, openMax, total, correct, mcCount, percent(autoPoints, total), openMax > 0);
    }

    public static int percent(int earned, int totalMax) {
        return totalMax <= 0 ? 0 : (int) Math.round(100.0 * earned / totalMax);
    }

    public static String reviewStatus(int openQuestions, int reviewedQuestions) {
        if (openQuestions == 0) return NONE;
        if (reviewedQuestions <= 0) return PENDING;
        return reviewedQuestions >= openQuestions ? REVIEWED : PARTIAL;
    }
}
