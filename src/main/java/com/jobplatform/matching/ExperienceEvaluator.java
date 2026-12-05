package com.jobplatform.matching;

import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.matching.MatchInputs.Vacancy;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.skills.RoleRegistry;
import com.jobplatform.skills.SkillRegistry;

import java.time.YearMonth;
import java.util.*;

/**
 * Counts only RELEVANT experience. Two years testing APIs with Postman counts toward a QA / Software Tester / API Tester
 * vacancy; an extra year in customer support does not become a third year of QA.
 *
 * An entry is relevant when its role title belongs to one of the vacancy's role families, or its description shows the
 * vacancy's skills. For internships and entry-level roles, relevant projects and coursework are accepted as evidence.
 */
public final class ExperienceEvaluator {

    public enum Status {
        /** The vacancy states no minimum. */
        NO_REQUIREMENT,
        /** Enough relevant, dated experience. */
        MET,
        /** Entry-level role and relevant projects or coursework are shown. */
        MET_BY_PROJECTS,
        /** Confirmed gap: dated relevant experience exists (or the listed work is all unrelated) and it is below the minimum. */
        SHORT,
        /** Missing evidence, not a gap: no work history, or relevant work without usable dates. Needs a human look. */
        UNVERIFIED
    }

    public record Result(Status status, int requiredMonths, int relevantMonths, int relevantEntries,
                         int undatedRelevantEntries, int unrelatedEntries, int relevantProjects, int relevantCoursework) {
    }

    private ExperienceEvaluator() {
    }

    public static Result evaluate(Candidate c, Vacancy v, YearMonth now) {
        int requiredMonths = v.minYears() * 12;
        Set<String> wanted = new LinkedHashSet<>(v.requiredSkillIds());
        wanted.addAll(v.preferredSkillIds());

        int relevantMonths = 0, relevantEntries = 0, undated = 0, unrelated = 0;
        for (Experience e : c.experience()) {
            if (isRelevant(text(e.getRole(), e.getDescription()), e.getRole(), v, wanted, false)) {
                relevantEntries++;
                OptionalInt months = DurationParser.months(e.getDuration(), now);
                if (months.isPresent()) relevantMonths += months.getAsInt();
                else undated++;
            } else {
                unrelated++;
            }
        }
        int projects = 0;
        for (Project p : c.projects()) {
            if (isRelevant(text(p.getTitle(), p.getDescription()), null, v, wanted, v.entryLevel())) projects++;
        }
        int coursework = 0;
        for (String course : c.coursework()) {
            if (isRelevant(course, null, v, wanted, v.entryLevel())) coursework++;
        }

        Status status;
        if (requiredMonths == 0) {
            status = Status.NO_REQUIREMENT;
        } else if (relevantMonths >= requiredMonths) {
            status = Status.MET;
        } else if (v.entryLevel() && (projects > 0 || coursework > 0)) {
            status = Status.MET_BY_PROJECTS;
        } else if (undated > 0 || c.experience().isEmpty()) {
            status = Status.UNVERIFIED;
        } else {
            status = Status.SHORT;
        }
        return new Result(status, requiredMonths, relevantMonths, relevantEntries, undated, unrelated, projects, coursework);
    }

    /** @param lenient entry-level evidence (projects, coursework): one matching skill is enough */
    private static boolean isRelevant(String text, String roleTitle, Vacancy v, Set<String> wantedSkills, boolean lenient) {
        if (roleTitle != null && !v.roleFamilyIds().isEmpty()) {
            for (String family : RoleRegistry.familiesFor(roleTitle)) {
                if (v.roleFamilyIds().contains(family)) return true;
            }
        }
        if (roleTitle == null && !v.roleFamilyIds().isEmpty()) {
            for (String family : RoleRegistry.familiesFor(text)) {
                if (v.roleFamilyIds().contains(family)) return true;
            }
        }
        if (wantedSkills.isEmpty()) return false;
        int hits = 0;
        for (String id : wantedSkills) {
            if (SkillRegistry.mentionedIn(text, SkillRegistry.displayName(id))) hits++;
        }
        // One hit is enough when the vacancy lists at most two skills; otherwise ask for two.
        return hits >= (lenient ? 1 : Math.min(2, wantedSkills.size()));
    }

    static String text(String a, String b) {
        return (a == null ? "" : a) + " " + (b == null ? "" : b);
    }
}
