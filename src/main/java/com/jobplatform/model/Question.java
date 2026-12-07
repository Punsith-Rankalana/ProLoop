package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Question {
    private String text;
    private List<String> options;
    /** Zero-based index of the correct option — never exposed to seekers. */
    private int correctOptionIndex;

    /** MULTIPLE_CHOICE (also when null, for exams made before open-ended questions) or OPEN_ENDED. */
    private String type;
    /** Points for a full answer. Null counts as 1, so older exams score exactly as before. */
    private Integer points;
    /** Open-ended only. Recruiter-only, never sent to candidates. */
    private List<RubricCriterion> rubric;
    /** Model answer or notes for the marker. Recruiter-only. */
    private String answerKey;
    /** The skill this question checks, if any. */
    private String skill;
}