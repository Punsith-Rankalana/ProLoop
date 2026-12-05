package com.jobplatform.cv;

import com.jobplatform.matching.DurationParser;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.skills.SkillRegistry;

import java.time.YearMonth;
import java.util.*;

/**
 * Turns the model's untrusted answer about an uploaded CV into safe, grounded data. Nothing is kept unless the CV text
 * supports it: invented skills, roles and projects are dropped, unreadable dates are marked uncertain instead of guessed.
 */
public final class CvExtractionValidator {

    public static final int MAX_SKILLS = 40, MAX_EXPERIENCE = 15, MAX_PROJECTS = 10, MAX_COURSEWORK = 20;
    static final int MAX_SHORT = 120, MAX_DESCRIPTION = 400;

    private CvExtractionValidator() {
    }

    public record Validated(List<String> skills, List<Experience> experience, List<Project> projects,
                            List<String> coursework, List<String> uncertainFields) {
        public static Validated empty() {
            return new Validated(List.of(), List.of(), List.of(), List.of(), List.of());
        }
    }

    @SuppressWarnings("unchecked")
    public static Validated validate(Map<String, Object> raw, String cvText, YearMonth now) {
        if (raw == null || cvText == null) return Validated.empty();
        String haystack = " " + SkillRegistry.words(cvText) + " ";
        Set<String> uncertain = new LinkedHashSet<>();

        List<String> skills = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String s : strings(raw.get("skills"), MAX_SKILLS * 2, 60)) {
            String id = SkillRegistry.idFor(s);
            if (id.isEmpty() || !supportedByText(cvText, s, id)) continue;
            if (seen.add(id)) skills.add(s);
            if (skills.size() >= MAX_SKILLS) break;
        }

        List<Experience> experience = new ArrayList<>();
        if (raw.get("roles") instanceof List<?> roles) {
            for (Object o : roles) {
                if (!(o instanceof Map<?, ?> m) || experience.size() >= MAX_EXPERIENCE) continue;
                String role = text(m.get("role"), MAX_SHORT);
                if (role == null || !haystack.contains(" " + SkillRegistry.words(role) + " ")) continue; // role must be in the CV
                String org = text(m.get("organization"), MAX_SHORT);
                String duration = text(m.get("duration"), 60);
                if (duration == null || DurationParser.months(duration, now).isEmpty()) {
                    duration = null;
                    uncertain.add("experienceDates");
                }
                String description = text(m.get("description"), MAX_DESCRIPTION);
                if (description != null && !grounded(description, haystack)) description = null;
                experience.add(Experience.builder().role(role).organization(org).duration(duration).description(description).build());
            }
        }

        List<Project> projects = new ArrayList<>();
        if (raw.get("projects") instanceof List<?> ps) {
            for (Object o : ps) {
                if (!(o instanceof Map<?, ?> m) || projects.size() >= MAX_PROJECTS) continue;
                String title = text(m.get("title"), MAX_SHORT);
                if (title == null || !haystack.contains(" " + SkillRegistry.words(title) + " ")) continue;
                String description = text(m.get("description"), MAX_DESCRIPTION);
                if (description != null && !grounded(description, haystack)) description = null;
                projects.add(Project.builder().title(title).description(description).build());
            }
        }

        List<String> coursework = new ArrayList<>();
        for (String c : strings(raw.get("coursework"), MAX_COURSEWORK * 2, MAX_SHORT)) {
            if (haystack.contains(" " + SkillRegistry.words(c) + " ")) coursework.add(c);
            if (coursework.size() >= MAX_COURSEWORK) break;
        }

        if (experience.isEmpty()) uncertain.add("workHistory");
        return new Validated(skills, experience, projects, coursework, new ArrayList<>(uncertain));
    }

    /** Ambiguous names (Go, Excel...) need the exact capitalisation in the CV, other skills any alias. */
    static boolean supportedByText(String cvText, String rawSkill, String id) {
        if (SkillRegistry.isAmbiguous(id)) {
            return cvText.contains(rawSkill) || cvText.contains(SkillRegistry.displayName(id));
        }
        return SkillRegistry.mentionedIn(cvText, rawSkill);
    }

    private static boolean grounded(String s, String haystack) {
        for (String w : SkillRegistry.words(s).split(" ")) {
            if (w.length() >= 5 && haystack.contains(" " + w + " ")) return true;
        }
        return false;
    }

    private static String text(Object o, int max) {
        if (!(o instanceof String s)) return null;
        String t = s.trim();
        return t.isEmpty() ? null : (t.length() > max ? t.substring(0, max) : t);
    }

    private static List<String> strings(Object o, int maxItems, int maxChars) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                String t = text(x, maxChars);
                if (t != null && !out.contains(t)) out.add(t);
                if (out.size() >= maxItems) break;
            }
        }
        return out;
    }
}
