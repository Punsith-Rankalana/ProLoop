
package com.jobplatform.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RatingResponse {
    private String id;
    private String interviewId;
    private String reviewerId;
    private String reviewerName;
    private String seekerId;
    private String listingId;
    private String listingTitle;
    private int score;
    private String comment;
    private Instant createdAt;
}