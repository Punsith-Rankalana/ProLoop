package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "ratings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "interview_reviewer_unique",
        def = "{'interviewId': 1, 'reviewerId': 1}", unique = true)
public class Rating {

    @Id
    private String id;

    private String interviewId;

    private String reviewerId;

    private String reviewerName;

    private String seekerId;

    private String listingId;

    private String listingTitle;

    /** 1–5 inclusive. */
    private int score;

    private String comment;

    @CreatedDate
    private Instant createdAt;
}