package com.jobplatform.dto.response;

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
    private String userId;
    private String name;
    private List<String> skills;
    private List<String> matchedSkills;
    private int matchScore;
    private int yearsOfExperience;
    private String githubLink;
    private String cvUrl;
    private List<Sector> preferredSectors;
}
