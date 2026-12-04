package com.jobplatform.dto.response;

import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.model.Sector;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class SeekerProfileResponse {
    private String id;
    private String userId;
    private List<String> skills;
    private int yearsOfExperience;
    private List<Experience> experience;
    private List<Project> projects;
    private String githubLink;
    private String cvUrl;
    private List<Sector> preferredSectors;
    private String country;
    private String city;
    private List<String> coursework;
}