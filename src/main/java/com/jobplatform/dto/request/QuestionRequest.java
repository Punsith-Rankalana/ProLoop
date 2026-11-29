package com.jobplatform.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class QuestionRequest {

    @NotBlank
    private String text;

    @NotEmpty
    @Size(min = 2, max = 6)
    private List<String> options;

    @Min(0)
    private int correctOptionIndex;
}