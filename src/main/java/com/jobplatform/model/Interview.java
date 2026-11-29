package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "interviews")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Interview {

    @Id
    private String id;

    @Indexed
    private String applicationId;

    @Indexed
    private String listingId;

    private String companyId;

    @Indexed
    private String seekerId;

    /** Denormalised for display without extra joins. */
    private String seekerName;
    private String listingTitle;
    private String companyName;

    private Instant scheduledAt;

    private int durationMinutes;

    private String meetingLink;

    private String notes;

    @Builder.Default
    private InterviewStatus status = InterviewStatus.SCHEDULED;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}