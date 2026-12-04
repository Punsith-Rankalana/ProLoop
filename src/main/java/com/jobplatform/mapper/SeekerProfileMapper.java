package com.jobplatform.mapper;

import com.jobplatform.dto.request.ExperienceDto;
import com.jobplatform.dto.request.ProjectDto;
import com.jobplatform.dto.request.SeekerProfileRequest;
import com.jobplatform.dto.response.SeekerProfileResponse;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.model.SeekerProfile;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class SeekerProfileMapper {

    public void applyRequest(SeekerProfile profile, SeekerProfileRequest request) {
        profile.setSkills(request.getSkills() != null ? request.getSkills() : Collections.emptyList());
        profile.setSkillIds(com.jobplatform.skills.SkillRegistry.idsOf(profile.getSkills()));
        profile.setYearsOfExperience(request.getYearsOfExperience());
        profile.setPreferredSectors(request.getPreferredSectors() != null ? request.getPreferredSectors() : Collections.emptyList());
        profile.setCountry(request.getCountry() == null || request.getCountry().isBlank() ? null : request.getCountry().trim());
        profile.setCity(request.getCity() == null || request.getCity().isBlank() ? null : request.getCity().trim());
        profile.setCoursework(request.getCoursework() != null ? request.getCoursework() : Collections.emptyList());
        profile.setGithubLink(request.getGithubLink());

        List<Experience> experience = request.getExperience() == null
                ? Collections.emptyList()
                : request.getExperience().stream().map(this::toExperience).collect(Collectors.toList());
        profile.setExperience(experience);

        List<Project> projects = request.getProjects() == null
                ? Collections.emptyList()
                : request.getProjects().stream().map(this::toProject).collect(Collectors.toList());
        profile.setProjects(projects);
    }

    public SeekerProfileResponse toResponse(SeekerProfile profile) {
        return SeekerProfileResponse.builder()
                .id(profile.getId())
                .userId(profile.getUserId())
                .skills(profile.getSkills())
                .yearsOfExperience(profile.getYearsOfExperience())
                .experience(profile.getExperience())
                .projects(profile.getProjects())
                .githubLink(profile.getGithubLink())
                .cvUrl(profile.getCvFileKey() != null ? "/cv/me" : null)
                .preferredSectors(profile.getPreferredSectors())
                .country(profile.getCountry())
                .city(profile.getCity())
                .coursework(profile.getCoursework())
                .build();
    }

    private Experience toExperience(ExperienceDto dto) {
        return Experience.builder()
                .role(dto.getRole())
                .organization(dto.getOrganization())
                .duration(dto.getDuration())
                .description(dto.getDescription())
                .build();
    }

    private Project toProject(ProjectDto dto) {
        return Project.builder()
                .title(dto.getTitle())
                .description(dto.getDescription())
                .link(dto.getLink())
                .build();
    }
}
