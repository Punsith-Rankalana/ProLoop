package com.jobplatform.dto.request;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * Every field after "qualifications" is optional so older clients keep working. For ON_SITE and HYBRID roles the
 * office city and country are required (checked in ListingServiceImpl).
 */
@Data
public class ListingRequest {

    @NotBlank
    @Size(max = 200)
    private String title;

    @Size(max = 20000)
    private String description;

    /** Opportunity type: JOB, INTERNSHIP or FREELANCING. */
    @NotNull
    private Sector sector;

    @Size(max = 30)
    private List<@Size(max = 60) String> requiredSkills;

    @Min(0)
    private int requiredExperienceYears;

    private String qualifications;

    // ── Structured fields ─────────────────────────────────────────────────────
    private JobCategory category;
    private EmploymentType employmentType;
    private WorkMode workMode;

    @Size(max = 80)
    private String officeCity;

    @Size(max = 80)
    private String officeCountry;

    /** For REMOTE roles. Empty or missing means no location restriction. */
    @Size(max = 30)
    private List<@Size(max = 80) String> eligibleLocations;

    @Size(max = 30)
    private List<@Size(max = 60) String> preferredSkills;

    @Size(max = 15)
    private List<@Size(max = 300) String> responsibilities;

    /** The kind of work the minimum experience must be in, for example "QA / API testing". */
    @Size(max = 80)
    private String experienceRole;

    /** false = the experience is preferred, not required. Defaults to required. */
    private Boolean experienceRequired;

    /** Optional application deadline. */
    private Instant closesAt;

    /** MANUAL (default) or AI_ASSISTED when the recruiter confirmed a "fill from description" draft. */
    @Size(max = 20)
    private String structureSource;
}
