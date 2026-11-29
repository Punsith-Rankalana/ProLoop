package com.jobplatform.dto.response;

import com.jobplatform.model.InterviewStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class InterviewResponse {
    private String id;
    private String applicationId;
    private String listingId;
    private String listingTitle;
    private String companyId;
    private String companyName;
    private String seekerId;
    private String seekerName;
    private Instant scheduledAt;
    private int durationMinutes;
    private String meetingLink;
    private String notes;
    private InterviewStatus status;
    private Instant createdAt;
}