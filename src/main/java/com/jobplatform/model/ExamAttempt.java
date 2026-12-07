package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "exam_attempts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "exam_seeker_unique", def = "{'examId': 1, 'seekerId': 1}", unique = true)
public class ExamAttempt {

    @Id
    private String id;

    private String examId;

    private String seekerId;

    private String seekerName;

    private String listingId;

    private int examVersion;

    private String applicationId;

    /** Selected option index per question, same order as Exam.questions. */
    private List<Integer> answers;

    /** Written answers per question, same order as Exam.questions (null for multiple-choice questions). */
    private List<String> textAnswers;
    /** Points from automatically graded questions. */
    private int autoPoints;
    private int totalPoints;
    /** Points a recruiter awarded to open-ended answers so far. */
    private List<ManualScore> manualScores;
    /** NONE (no open questions), PENDING, PARTIAL or REVIEWED. */
    private String reviewStatus;
    private Instant reviewedAt;

    /** Percentage score 0–100. */
    private int score;

    private int correctCount;

    private int totalQuestions;

    @CreatedDate
    private Instant submittedAt;
}