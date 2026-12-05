package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * Profile shared by Students and Freelancers. They were modeled as one
 * document because their required fields are identical (skills,
 * experience, projects, GitHub link, preferred sectors, CV) - giving
 * them separate classes would just duplicate fields and code, with no
 * difference in behavior between the two roles.
 */
@Document(collection = "seeker_profiles")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeekerProfile {

    @Id
    private String id;

    @Indexed(unique = true)
    private String userId;

    private List<String> skills;

    /** Stable skill ids derived from skills (SkillRegistry). Source of truth for matching. */
    private List<String> skillIds;

    private int yearsOfExperience;

    private List<Experience> experience;

    private List<Project> projects;

    private String githubLink;

    /** Legacy public URL. Cleared by the migration; new CVs use cvFileKey. */
    private String cvUrl;

    /** Key of the private CV file ("cv/<uuid>.pdf"). Files are never deleted or overwritten on replacement. */
    private String cvFileKey;

    private String cvOriginalName;

    private List<Sector> preferredSectors;

    /** Where the seeker lives. Used to check remote eligibility and on-site / hybrid locations. */
    private String country;
    private String city;

    /** Relevant courses. Counts as evidence for internships and entry-level roles. */
    private List<String> coursework;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    private double[] embedding;
    private String embeddingHash;
}
