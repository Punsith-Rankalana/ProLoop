package com.jobplatform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class GenerateExamRequest {

    @NotBlank
    private String listingId;

    @Size(max = 60)
    private String jobCategory;

    @Size(max = 15)
    private List<@Size(max = 60) String> skills;

    /** EASY, MEDIUM or HARD. */
    @Size(max = 10)
    private String difficulty;

    @Min(0)
    @Max(240)
    private int durationMinutes;

    @Min(1)
    @Max(20)
    private int questionCount = 8;

    /** MULTIPLE_CHOICE and/or OPEN_ENDED. Empty means multiple choice. */
    @Size(max = 2)
    private List<String> questionTypes;

    /** The company's own instructions for the assessment. */
    @Size(max = 1000)
    private String instructions;
}
