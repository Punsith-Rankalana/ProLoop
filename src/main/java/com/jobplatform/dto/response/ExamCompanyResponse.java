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
public class ExamCompanyResponse {
    private String id;
    private String listingId;
    private String title;
    private int version;
    private int timeLimitMinutes;
    private String source;
    private int totalPoints;
    private int questionCount;
    private Instant createdAt;
    private List<QuestionWithAnswerResponse> questions;
}