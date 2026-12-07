package com.jobplatform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** The recruiter's edited version of a draft. Saved as sent, after validation. */
@Data
public class UpdateExamDraftRequest {
    @NotBlank
    @Size(max = 200)
    private String title;

    @Min(0)
    @Max(240)
    private int timeLimitMinutes;

    @NotNull
    @Valid
    @Size(max = 20)
    private List<QuestionRequest> questions;
}
