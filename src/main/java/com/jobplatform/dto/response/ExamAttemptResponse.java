package com.jobplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ExamAttemptResponse {
    private String id;
    private String examId;
    private String seekerId;
    private String seekerName;
    private String listingId;
    private int examVersion;
    private String listingTitle;
    private List<Integer> answers;
    private List<String> textAnswers;
    /** NONE, PENDING, PARTIAL or REVIEWED. While not REVIEWED the score is provisional: open answers count as zero. */
    private String reviewStatus;
    private int autoPoints;
    private int totalPoints;
    private List<com.jobplatform.model.ManualScore> manualScores;
    /** Recruiter view only: the open-ended questions with their rubric and answer key, for marking. Null for candidates. */
    private List<ReviewItem> reviewItems;

    @lombok.Data
    @lombok.AllArgsConstructor
    @lombok.NoArgsConstructor
    public static class ReviewItem {
        private int index;
        private String text;
        private int points;
        private List<com.jobplatform.model.RubricCriterion> rubric;
        private String answerKey;
    }
    private int score;
    private int correctCount;
    private int totalQuestions;
    private Instant submittedAt;
}