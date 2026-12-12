package com.jobplatform.cv;

import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.model.CvContent;
import com.jobplatform.skills.SkillRegistry;

/** Turns the stored content of one CV version into scoring evidence. The one place that does it, for analysis and chat alike. */
public final class CvEvidence {

    private CvEvidence() {
    }

    public static Candidate candidateOf(CvContent c) {
        if (c == null) return Candidate.of(null, null, null, null, 0);
        return Candidate.of(SkillRegistry.idsOf(c.getSkills()), c.getExperience(), c.getProjects(), c.getCoursework(), 0);
    }
}
