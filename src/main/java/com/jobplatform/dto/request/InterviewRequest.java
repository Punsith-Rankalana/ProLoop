package com.jobplatform.dto.request;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.Instant;

@Data
public class InterviewRequest {

    @NotBlank
    private String applicationId;

    @NotNull
    @Future
    private Instant scheduledAt;

    @Min(15)
    private int durationMinutes;

    private String meetingLink;

    private String notes;
}