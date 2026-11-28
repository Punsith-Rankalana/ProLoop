package com.jobplatform.dto.request;

import com.jobplatform.model.Sector;
import lombok.Data;

import java.util.List;

@Data
public class SeekerProfileRequest {

    private List<String> skills;

    private int yearsOfExperience;

    private List<ExperienceDto> experience;

    private List<ProjectDto> projects;

    private String githubLink;

    private List<Sector> preferredSectors;
}