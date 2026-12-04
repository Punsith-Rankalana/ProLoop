package com.jobplatform.listing;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;

import java.util.List;

/**
 * The structured fields of a listing as a draft. Every field may be null/empty ("not known"): AI suggestions leave
 * uncertain fields blank, and a recruiter's confirmed values are carried in the same shape.
 */
public record ListingDraft(
        Sector sector,
        JobCategory category,
        EmploymentType employmentType,
        WorkMode workMode,
        String officeCity,
        String officeCountry,
        List<String> eligibleLocations,
        List<String> requiredSkills,
        List<String> preferredSkills,
        List<String> responsibilities,
        Integer requiredExperienceYears,
        String experienceRole,
        Boolean experienceRequired) {

    public static ListingDraft empty() {
        return new ListingDraft(null, null, null, null, null, null, List.of(), List.of(), List.of(), List.of(), null, null, null);
    }
}
