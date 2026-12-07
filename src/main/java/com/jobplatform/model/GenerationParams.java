package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** What the recruiter asked the generator for. Kept on the draft so the same request is never generated twice. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerationParams {
    private String category;
    private List<String> skills;
    /** EASY, MEDIUM or HARD. */
    private String difficulty;
    private int questionCount;
    /** MULTIPLE_CHOICE and/or OPEN_ENDED. */
    private List<String> types;
    private int durationMinutes;
    /** The company's own instructions for the assessment. */
    private String instructions;
}
