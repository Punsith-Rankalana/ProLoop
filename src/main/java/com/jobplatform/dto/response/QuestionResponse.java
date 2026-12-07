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
public class QuestionResponse {
    private int index;
    private String text;
    private List<String> options;
    /** MULTIPLE_CHOICE or OPEN_ENDED. */
    private String type;
    private int points;
    // correctOptionIndex intentionally omitted
}