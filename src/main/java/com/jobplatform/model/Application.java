package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "applications")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "listing_seeker_unique", def = "{'listingId': 1, 'seekerId': 1}", unique = true)
public class Application {

    @Id
    private String id;

    private String listingId;

    /** Denormalised — avoids extra lookup when company queries by listing. */
    private String companyId;

    private String seekerId;

    private String coverNote;

    /** Score computed at application time so sorting is cheap. */
    private int matchScore;

    private List<String> matchedSkills;

    @Builder.Default
    private ApplicationStatus status = ApplicationStatus.PENDING;

    @CreatedDate
    private Instant appliedAt;

    @LastModifiedDate
    private Instant updatedAt;
}
