package com.jobplatform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class ReviewAttemptRequest {

    @NotEmpty
    @Valid
    @Size(max = 20)
    private List<Item> scores;

    @Data
    public static class Item {
        private int questionIndex;
        private int points;
        @Size(max = 1000)
        private String comment;
    }
}
