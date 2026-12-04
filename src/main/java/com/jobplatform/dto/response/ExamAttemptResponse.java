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
public class ExamAttemptResponse {
    private String id;
    private String examId;
    private String seekerId;
    private String seekerName;
    private String listingId;
    private int examVersion;
    private String listingTitle;
    private List<Integer> answers;
    private int score;
    private int correctCount;
    private int totalQuestions;
    private Instant submittedAt;
}