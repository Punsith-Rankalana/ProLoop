package com.jobplatform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class ExamRequest {

    @NotBlank
    private String title;

    @NotEmpty
    @Valid
    private List<QuestionRequest> questions;

    @Min(0)
    private int timeLimitMinutes;
}