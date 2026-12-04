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
public class AssignExamResponse {

    private List<ExamAssignmentResponse> assigned;
    private List<Skipped> skipped;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Skipped {
        private String applicationId;
        private String reason;
    }
}
