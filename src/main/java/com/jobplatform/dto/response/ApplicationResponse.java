package com.jobplatform.dto.response;

import com.jobplatform.model.ApplicationStatus;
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
public class ApplicationResponse {

    // ── Application core ────────────────────────────────
    private String id;
    private ApplicationStatus status;
    private String coverNote;
    private int matchScore;
    private List<String> matchedSkills;
    private Instant appliedAt;

    // ── Listing info ─────────────────────────────────────
    private String listingId;
    private String listingTitle;
    private Sector listingSector;
    private String companyName;
    private List<String> listingRequiredSkills;

    // ── Seeker info ───────────────────────────────────────
    private String seekerId;
    private String seekerName;
    private List<String> seekerSkills;
    private int yearsOfExperience;
    private String githubLink;
    private String cvUrl;
}