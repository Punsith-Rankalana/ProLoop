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
public class SeekerRatingSummaryResponse {
    private String seekerId;
    private double averageScore;
    private int totalRatings;
    private List<RatingResponse> ratings;
}