package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * The evidence of one CV. Deliberately holds only skills, work history, projects and coursework: no name, photo, age or
 * contact details, so nothing personal can reach a score.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvContent {
    private String headline;
    private String summary;
    private List<String> skills;
    private List<Experience> experience;
    private List<Project> projects;
    private List<String> coursework;
    private String githubLink;
    /** skill id -> sentence of the CV text where it was found (uploads only). */
    private Map<String, String> excerpts;
}
