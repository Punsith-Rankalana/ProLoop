package com.jobplatform.dto.response;

import com.jobplatform.model.ApplicationStatus;
import com.jobplatform.model.Sector;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MatchedCandidateResponse {
    /** Applicants only: the application this row comes from. CV access goes through it. */
    private String applicationId;
    private ApplicationStatus status;
    private String userId;
    private String name;
    private List<String> skills;
    private List<String> matchedSkills;
    private int matchScore;
    private int yearsOfExperience;
    private String githubLink;
    /** True when a CV was submitted with the application. Download via /api/cv/application/{applicationId}. */
    private boolean hasCv;
    private List<Sector> preferredSectors;
}
