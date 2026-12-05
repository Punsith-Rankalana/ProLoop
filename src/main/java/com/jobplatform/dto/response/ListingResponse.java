package com.jobplatform.dto.response;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.ListingStatus;
import com.jobplatform.model.WorkMode;
import com.jobplatform.model.Sector;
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
public class ListingResponse {
    private String id;
    private String companyId;
    private String companyName;
    private String title;
    private String description;
    private Sector sector;
    private List<String> requiredSkills;
    private int requiredExperienceYears;
    private String qualifications;
    private ListingStatus status;
    private boolean hasExam;

    private JobCategory category;
    private EmploymentType employmentType;
    private WorkMode workMode;
    private String officeCity;
    private String officeCountry;
    private List<String> eligibleLocations;
    private List<String> preferredSkills;
    private List<String> responsibilities;
    private String experienceRole;
    private boolean experienceRequired;
    private Instant closesAt;
    private String structureSource;
    private Instant createdAt;
}