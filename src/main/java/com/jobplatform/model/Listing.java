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
import java.util.List;

@Document(collection = "listings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Listing {

    @Id
    private String id;

    @Indexed
    private String companyId;

    /** Denormalised from CompanyProfile at creation time for efficient reads. */
    private String companyName;

    private String title;

    private String description;

    private Sector sector;

    /** Skills the system uses to match seekers. */
    private List<String> requiredSkills;

    /** Minimum years of experience required (0 = no minimum). */
    private int requiredExperienceYears;

    /** Free-text qualification notes shown to candidates (not used for auto-match). */
    private String qualifications;

    @Builder.Default
    private ListingStatus status = ListingStatus.OPEN;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    private double[] embedding;
    private String embeddingHash;
}
