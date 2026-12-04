package com.jobplatform.matching;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.matching")
public class MatchingProperties {

    /** Most vacancies that may reach the reranker. Applied BEFORE reranking. Tune with real results. */
    private int shortlistSize = 200;
    /** How many of the seeker's skills are used as index lookups. */
    private int maxSkillProbes = 8;
    private int maxRoleProbes = 3;
    /** Lowest score that counts as a suitable match. */
    private int minScore = 30;
    private int maxPageSize = 50;
    /** Shortlist size used only when checking which filter to relax on an empty result. */
    private int relaxCheckSize = 40;

    private int requiredSkillsWeight = 50;
    private int preferredSkillsWeight = 15;
    private int experienceWeight = 25;
    private int responsibilitiesWeight = 10;

    public MatchInputs.Weights weights() {
        return new MatchInputs.Weights(requiredSkillsWeight, preferredSkillsWeight, experienceWeight, responsibilitiesWeight);
    }
}
