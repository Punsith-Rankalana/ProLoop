package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SubmitAttemptRequest {

    @NotNull
    private List<Integer> answers;

    /** Written answers for open-ended questions, same order as the exam's questions (null or empty for others). */
    @jakarta.validation.constraints.Size(max = 20)
    private List<@jakarta.validation.constraints.Size(max = 6000) String> textAnswers;
}