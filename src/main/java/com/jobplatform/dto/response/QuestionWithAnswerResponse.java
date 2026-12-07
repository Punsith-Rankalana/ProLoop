package com.jobplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class QuestionWithAnswerResponse {
    private int index;
    private String text;
    private List<String> options;
    private int correctOptionIndex;
    private String type;
    private int points;
    /** Recruiter-only. */
    private java.util.List<com.jobplatform.model.RubricCriterion> rubric;
    private String answerKey;
    private String skill;
}