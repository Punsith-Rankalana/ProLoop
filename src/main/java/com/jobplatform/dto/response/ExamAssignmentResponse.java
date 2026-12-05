package com.jobplatform.dto.response;

import com.jobplatform.model.AssignmentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ExamAssignmentResponse {
    private String id;
    private String examId;
    private int examVersion;
    private String listingId;
    private String applicationId;
    private String seekerId;
    private String seekerName;
    private AssignmentStatus status;
    private Instant assignedAt;
}
