package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SubmitAttemptRequest {

    @NotNull
    private List<Integer> answers;
}