package com.jobplatform.listing;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;
import com.jobplatform.skills.SkillRegistry;

import java.util.*;

/** Turns untrusted model output (already parsed to Maps/Lists) into a safe ListingDraft. Pure, no AI calls. */
public final class ListingDraftValidator {

    public static final int MAX_SKILLS = 30;
    public static final int MAX_RESPONSIBILITIES = 15;
    public static final int MAX_LOCATIONS = 30;
    static final int MAX_SKILL_CHARS = 60;
    static final int MAX_RESPONSIBILITY_CHARS = 300;
    static final int MAX_SHORT_TEXT = 80;
    static final int MAX_YEARS = 30;

    private ListingDraftValidator() {
    }

    /**
     * @param raw         what the model returned
     * @param description the text the recruiter pasted: skills the text never mentions are dropped (guards against
     *                    invented skills), and so are responsibilities that share no words with it
     */
    public static ListingDraft validate(Map<String, Object> raw, String description) {
        if (raw == null) return ListingDraft.empty();
        String text = description == null ? "" : description;
        return new ListingDraft(
                enumOf(Sector.class, raw.get("sector")),
                enumOf(JobCategory.class, raw.get("category")),
                enumOf(EmploymentType.class, raw.get("employmentType")),
                enumOf(WorkMode.class, raw.get("workMode")),
                shortText(raw.get("officeCity")),
                shortText(raw.get("officeCountry")),
                strings(raw.get("eligibleLocations"), MAX_LOCATIONS, MAX_SHORT_TEXT),
                skills(raw.get("requiredSkills"), text),
                skills(raw.get("preferredSkills"), text),
                responsibilities(raw.get("responsibilities"), text),
                years(raw.get("requiredExperienceYears")),
                shortText(raw.get("experienceRole")),
                raw.get("experienceRequired") instanceof Boolean b ? b : null);
    }

    /** For every field the recruiter has already confirmed (non-null / non-empty) keep theirs, otherwise take the suggestion. */
    public static ListingDraft merge(ListingDraft suggestion, ListingDraft confirmed) {
        if (confirmed == null) return suggestion;
        if (suggestion == null) return confirmed;
        return new ListingDraft(
                pick(confirmed.sector(), suggestion.sector()),
                pick(confirmed.category(), suggestion.category()),
                pick(confirmed.employmentType(), suggestion.employmentType()),
                pick(confirmed.workMode(), suggestion.workMode()),
                pickText(confirmed.officeCity(), suggestion.officeCity()),
                pickText(confirmed.officeCountry(), suggestion.officeCountry()),
                pickList(confirmed.eligibleLocations(), suggestion.eligibleLocations()),
                pickList(confirmed.requiredSkills(), suggestion.requiredSkills()),
                pickList(confirmed.preferredSkills(), suggestion.preferredSkills()),
                pickList(confirmed.responsibilities(), suggestion.responsibilities()),
                pick(confirmed.requiredExperienceYears(), suggestion.requiredExperienceYears()),
                pickText(confirmed.experienceRole(), suggestion.experienceRole()),
                pick(confirmed.experienceRequired(), suggestion.experienceRequired()));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static <T> T pick(T confirmed, T suggestion) {
        return confirmed != null ? confirmed : suggestion;
    }

    private static String pickText(String confirmed, String suggestion) {
        return confirmed != null && !confirmed.isBlank() ? confirmed : suggestion;
    }

    private static List<String> pickList(List<String> confirmed, List<String> suggestion) {
        return confirmed != null && !confirmed.isEmpty() ? confirmed : (suggestion == null ? List.of() : suggestion);
    }

    private static <E extends Enum<E>> E enumOf(Class<E> type, Object value) {
        if (!(value instanceof String s) || s.isBlank()) return null;
        String key = s.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (E e : type.getEnumConstants()) {
            if (e.name().equals(key)) return e;
        }
        return null;
    }

    private static String shortText(Object value) {
        if (!(value instanceof String s)) return null;
        String t = s.trim();
        return t.isEmpty() || t.length() > MAX_SHORT_TEXT ? null : t;
    }

    private static Integer years(Object value) {
        if (!(value instanceof Number n)) return null;
        double d = n.doubleValue();
        if (Double.isNaN(d) || d < 0 || d > MAX_YEARS) return null;
        return (int) Math.round(d);
    }

    private static List<String> strings(Object value, int maxItems, int maxChars) {
        List<String> out = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s) {
                    String t = s.trim();
                    if (!t.isEmpty() && t.length() <= maxChars && !out.contains(t)) out.add(t);
                    if (out.size() >= maxItems) break;
                }
            }
        }
        return out;
    }

    private static List<String> skills(Object value, String description) {
        Set<String> seenIds = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (String s : strings(value, MAX_SKILLS * 2, MAX_SKILL_CHARS)) {
            String id = SkillRegistry.idFor(s);
            if (id.isEmpty() || !SkillRegistry.mentionedIn(description, s)) continue;
            if (seenIds.add(id)) out.add(s);
            if (out.size() >= MAX_SKILLS) break;
        }
        return out;
    }

    private static List<String> responsibilities(Object value, String description) {
        Set<String> descWords = new HashSet<>(Arrays.asList(SkillRegistry.words(description).split(" ")));
        List<String> out = new ArrayList<>();
        for (String r : strings(value, MAX_RESPONSIBILITIES * 2, MAX_RESPONSIBILITY_CHARS)) {
            boolean grounded = false;
            for (String w : SkillRegistry.words(r).split(" ")) {
                if (w.length() >= 5 && descWords.contains(w)) {
                    grounded = true;
                    break;
                }
            }
            if (grounded) out.add(r);
            if (out.size() >= MAX_RESPONSIBILITIES) break;
        }
        return out;
    }
}
