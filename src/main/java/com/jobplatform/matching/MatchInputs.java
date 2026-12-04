package com.jobplatform.matching;

import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;

import java.util.List;
import java.util.Map;

/** Plain inputs of the scoring core. Built from a seeker profile today and from a submitted CV later. */
public final class MatchInputs {

    private MatchInputs() {
    }

    /** What a person can show. Contains nothing about what they WANT (preferences are not evidence). */
    public record Candidate(List<String> skillIds, List<Experience> experience, List<Project> projects,
                            List<String> coursework, int statedTotalYears) {
        public static Candidate of(List<String> skillIds, List<Experience> experience, List<Project> projects,
                                   List<String> coursework, int statedTotalYears) {
            return new Candidate(nz(skillIds), nz(experience), nz(projects), nz(coursework), statedTotalYears);
        }

        public boolean hasAnyEvidence() {
            return !skillIds.isEmpty() || !experience.isEmpty() || !projects.isEmpty() || !coursework.isEmpty();
        }
    }

    /** What a vacancy asks for. */
    public record Vacancy(String title, List<String> requiredSkillIds, Map<String, String> skillLabels,
                          List<String> preferredSkillIds, List<String> roleFamilyIds, List<String> responsibilities,
                          int minYears, boolean experienceRequired, boolean entryLevel) {
    }

    /** Component weights. A component that cannot be scored is left out and the rest are re-scaled. */
    public record Weights(int requiredSkills, int preferredSkills, int experience, int responsibilities) {
        public static Weights defaults() {
            return new Weights(50, 15, 25, 10);
        }
    }

    static <T> List<T> nz(List<T> l) {
        return l == null ? List.of() : l;
    }
}
