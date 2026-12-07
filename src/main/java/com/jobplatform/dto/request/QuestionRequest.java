package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * One question. type is MULTIPLE_CHOICE (default) or OPEN_ENDED. Multiple choice needs options and the correct index;
 * open-ended needs a rubric whose points add up to "points". Detailed rules are checked by ExamDraftValidator.
 */
@Data
public class QuestionRequest {

    @NotBlank
    @Size(max = 800)
    private String text;

    @Size(max = 6)
    private List<@Size(max = 200) String> options;

    private int correctOptionIndex;

    @Size(max = 30)
    private String type;

    /** Null means 1 for multiple choice. */
    private Integer points;

    @Size(max = 6)
    private List<RubricRequest> rubric;

    @Size(max = 1500)
    private String answerKey;

    @Size(max = 60)
    private String skill;

    @lombok.Data
    public static class RubricRequest {
        @Size(max = 200)
        private String criterion;
        private int points;
    }
}
