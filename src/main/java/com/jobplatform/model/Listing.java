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
import com.jobplatform.listing.ListingStructurer;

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

    // ── Structured fields (Phase 2) ───────────────────────────────────────────
    // "sector" above is the opportunity type: JOB, INTERNSHIP or FREELANCING.
    private JobCategory category;
    private EmploymentType employmentType;
    private WorkMode workMode;
    private String officeCity;
    private String officeCountry;
    /** For REMOTE roles: where candidates may live. Empty means no location restriction. */
    private List<String> eligibleLocations;
    private List<String> preferredSkills;
    private List<String> responsibilities;

    /** Source of truth for matching. Stable skill ids from SkillRegistry. Multikey-indexed. */
    private List<String> requiredSkillIds;
    private List<String> preferredSkillIds;
    /** Role families from RoleRegistry (QA Tester and Software Tester share one). Multikey-indexed. */
    private List<String> roleFamilyIds;

    /** Role or work type the minimum experience must come from, for example "QA / API testing". */
    private String experienceRole;
    @Builder.Default
    private boolean experienceRequired = true;

    /** Optional application deadline. */
    private Instant closesAt;
    /** closesAt, or far in the future when there is none: one indexed range query covers "not expired". */
    @Builder.Default
    private Instant openUntil = ListingStructurer.NO_DEADLINE;

    /** 0 = never structured (older listing that has not been migrated). */
    private int structureVersion;
    /** MANUAL, AI_ASSISTED (recruiter confirmed an AI draft) or INFERRED (rule-based suggestion for an old listing). */
    private String structureSource;
    /** Hash of the matching-relevant input. Changes when criteria change. */
    private String inputFingerprint;
    private int extractionSchemaVersion;
    /** Bumped whenever the matching-relevant input changes. Used to tell which scores are stale. */
    @Builder.Default
    private int criteriaVersion = 1;

    private double[] embedding;
    private String embeddingHash;
}
