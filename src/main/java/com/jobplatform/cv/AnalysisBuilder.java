package com.jobplatform.cv;

import com.jobplatform.matching.ExperienceEvaluator;
import com.jobplatform.matching.MatchCore;
import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.matching.MatchInputs.Vacancy;
import com.jobplatform.matching.MatchInputs.Weights;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.skills.SkillRegistry;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Compares the SUBMITTED CV evidence with a vacancy, using the one scoring core (MatchCore). The inputs contain skills,
 * work history, projects and coursework only. There is no name, photo, age or any other personal attribute here, so none
 * can affect a score. The recruiter decides; nothing here shortlists anyone.
 */
public final class AnalysisBuilder {

    /** Bump when MatchCore weights or this logic change: stored analyses of an older version are refreshed. */
    public static final int SCORING_VERSION = 1;

    private AnalysisBuilder() {
    }

    public record Quality(boolean readable, boolean enriched) {
        public static Quality full() {
            return new Quality(true, true);
        }
    }

    /** @param status SUPPORTED or NOT_SHOWN; @param excerpt a short quote from the CV, or null */
    public record Requirement(String label, boolean required, String status, String source, String excerpt) {
    }

    public record ExperienceSummary(String status, int requiredMonths, int relevantMonths, int relevantEntries,
                                    int relevantProjects, int relevantCoursework) {
    }

    /** @param percent null when the CV could not be read; @param status READY or NEEDS_REVIEW */
    public record Result(Integer percent, String status, List<String> reviewReasons, List<Requirement> requirements,
                         ExperienceSummary experience, List<String> notes) {
    }

    public static Result build(Candidate c, Vacancy v, Weights w, YearMonth now, Map<String, String> scannerExcerpts, Quality q) {
        if (!q.readable()) {
            return new Result(null, "NEEDS_REVIEW", List.of("The CV could not be read. Ask the applicant for another file, or review the original."),
                    List.of(), null, List.of());
        }
        MatchCore.Breakdown b = MatchCore.score(c, v, w, now);

        List<Requirement> reqs = new ArrayList<>();
        for (MatchCore.SkillEvidence s : b.required()) reqs.add(requirement(s, true, c, scannerExcerpts));
        for (MatchCore.SkillEvidence s : b.preferred()) reqs.add(requirement(s, false, c, scannerExcerpts));

        List<String> reasons = new ArrayList<>();
        if (!c.hasAnyEvidence()) reasons.add("No skills, work history or projects could be found on the CV.");
        if (b.experience().status() == ExperienceEvaluator.Status.UNVERIFIED) {
            reasons.add("Relevant experience could not be verified: the CV has no usable work history or dates.");
        }
        if (!q.enriched()) {
            reasons.add("Work history and projects were not read in detail; only skills were matched from the text.");
        }
        ExperienceEvaluator.Result e = b.experience();
        ExperienceSummary exp = new ExperienceSummary(e.status().name(), e.requiredMonths(), e.relevantMonths(),
                e.relevantEntries(), e.relevantProjects(), e.relevantCoursework());

        String status = reasons.isEmpty() ? "READY" : "NEEDS_REVIEW";
        return new Result(b.score(), status, reasons, reqs, exp, b.notes());
    }

    private static Requirement requirement(MatchCore.SkillEvidence s, boolean required, Candidate c, Map<String, String> scanner) {
        if (s.status() != MatchCore.SkillStatus.SUPPORTED) {
            return new Requirement(s.label(), required, "NOT_SHOWN", "", null);
        }
        String[] found = strongestEvidence(s, c, scanner); // {source, excerpt}
        return new Requirement(s.label(), required, "SUPPORTED", found[0], found[1]);
    }

    /**
     * The most convincing proof first: a work-history entry, then a project, then coursework, then the sentence found in the
     * CV text, and only then "listed in skills". A skill that is both listed and described is shown with its description.
     */
    static String[] strongestEvidence(MatchCore.SkillEvidence s, Candidate c, Map<String, String> scanner) {
        for (Experience e : c.experience()) {
            String body = (e.getRole() == null ? "" : e.getRole()) + " " + (e.getDescription() == null ? "" : e.getDescription());
            if (SkillRegistry.mentionedIn(body, s.label())) {
                return new String[]{"experience", CvSkillScanner.clip(body)};
            }
        }
        for (Project p : c.projects()) {
            String body = (p.getTitle() == null ? "" : p.getTitle()) + " " + (p.getDescription() == null ? "" : p.getDescription());
            if (SkillRegistry.mentionedIn(body, s.label())) {
                return new String[]{"project", CvSkillScanner.clip(body)};
            }
        }
        for (String course : c.coursework()) {
            if (SkillRegistry.mentionedIn(course, s.label())) {
                return new String[]{"coursework", CvSkillScanner.clip(course)};
            }
        }
        String scanned = scanner == null ? null : scanner.get(s.id());
        if (scanned != null) return new String[]{"cv-text", scanned};
        return new String[]{"skills", "Listed in the CV's skills"};
    }
}
