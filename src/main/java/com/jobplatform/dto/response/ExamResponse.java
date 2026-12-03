package com.jobplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ExamResponse {
    private String id;
    private String listingId;
    private String companyId;
    private String title;
    private int version;
    private int timeLimitMinutes;
    private int questionCount;
    private Instant createdAt;

    /** Populated for seekers — no correct answers. */
    private List<QuestionResponse> questions;
}