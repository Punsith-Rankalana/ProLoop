package com.jobplatform.matching;

import com.jobplatform.matching.MatchInputs.Candidate;
import com.jobplatform.matching.MatchInputs.Vacancy;
import com.jobplatform.matching.MatchInputs.Weights;
import com.jobplatform.model.Experience;
import com.jobplatform.model.Project;
import com.jobplatform.skills.SkillRegistry;

import java.time.YearMonth;
import java.util.*;

/**
 * THE scoring core. Job matching, CV evidence review and chatbot explanations all call this, so they cannot disagree.
 * It compares evidence with criteria and nothing else: seeker preferences (favourite sector, city...) are layered on
 * top by the search ranking and never enter this score, so recruiters never see preference-inflated numbers.
 *
 * Missing evidence is not a confirmed gap:
 *   a required skill with no evidence is NOT_SHOWN (the person may simply not have written it down),
 *   experience without usable dates is UNVERIFIED, only dated-but-too-short experience is SHORT.
 * Components that cannot be scored (no required skills listed, no minimum experience, unverifiable experience) are left
 * out and the remaining weights are re-scaled, so they neither help nor hurt.
 */
public final class MatchCore {

    public static final String NO_REQUIRED_SKILLS = "No required skills listed";

    public enum SkillStatus { SUPPORTED, NOT_SHOWN }

    /** @param source "skills", "experience", "project", "coursework" or "" */
    public record SkillEvidence(String id, String label, SkillStatus status, String source) {
    }

    /**
     * @param score          0-100, or null when the vacancy gives nothing to score against
     * @param needsReview    evidence is too thin to trust the number (no profile data, or unverifiable experience)
     */
    public record Breakdown(Integer score, boolean needsReview, List<SkillEvidence> required, List<SkillEvidence> preferred,
                            ExperienceEvaluator.Result experience, Double responsibilityRatio, List<String> notes) {

        public List<String> supportedRequired() {
            return required.stream().filter(s -> s.status() == SkillStatus.SUPPORTED).map(SkillEvidence::label).toList();
        }

        public List<String> notShownRequired() {
            return required.stream().filter(s -> s.status() == SkillStatus.NOT_SHOWN).map(SkillEvidence::label).toList();
        }

        public List<String> supportedPreferred() {
            return preferred.stream().filter(s -> s.status() == SkillStatus.SUPPORTED).map(SkillEvidence::label).toList();
        }

        public List<String> notShownPreferred() {
            return preferred.stream().filter(s -> s.status() == SkillStatus.NOT_SHOWN).map(SkillEvidence::label).toList();
        }
    }

    private MatchCore() {
    }

    public static Breakdown score(Candidate c, Vacancy v, Weights w, YearMonth now) {
        Map<String, String> evidenceText = evidenceTexts(c);
        List<SkillEvidence> required = skills(v.requiredSkillIds(), v.skillLabels(), c, evidenceText);
        List<SkillEvidence> preferred = skills(v.preferredSkillIds(), v.skillLabels(), c, evidenceText);
        ExperienceEvaluator.Result exp = ExperienceEvaluator.evaluate(c, v, now);
        Double responsibilityRatio = responsibilityRatio(v.responsibilities(), c, evidenceText);

        List<String> notes = new ArrayList<>();
        double weighted = 0, totalWeight = 0;

        if (required.isEmpty()) {
            notes.add(NO_REQUIRED_SKILLS);
        } else {
            double ratio = supported(required) / (double) required.size();
            weighted += w.requiredSkills() * ratio;
            totalWeight += w.requiredSkills();
        }
        if (!preferred.isEmpty()) {
            weighted += w.preferredSkills() * (supported(preferred) / (double) preferred.size());
            totalWeight += w.preferredSkills();
        }

        Double expRatio = switch (exp.status()) {
            case MET -> 1.0;
            case MET_BY_PROJECTS -> 0.8;
            case SHORT -> exp.requiredMonths() == 0 ? 0.0 : Math.min(0.99, exp.relevantMonths() / (double) exp.requiredMonths());
            case NO_REQUIREMENT, UNVERIFIED -> null;
        };
        if (expRatio != null) {
            double ew = v.experienceRequired() ? w.experience() : w.experience() / 2.0;
            weighted += ew * expRatio;
            totalWeight += ew;
        }
        if (responsibilityRatio != null) {
            weighted += w.responsibilities() * responsibilityRatio;
            totalWeight += w.responsibilities();
        }

        Integer score = totalWeight == 0 ? null : (int) Math.round(100 * weighted / totalWeight);
        boolean needsReview = !c.hasAnyEvidence() || exp.status() == ExperienceEvaluator.Status.UNVERIFIED;
        return new Breakdown(score, needsReview, required, preferred, exp, responsibilityRatio, notes);
    }

    // ── skills ───────────────────────────────────────────────────────────────

    private static List<SkillEvidence> skills(List<String> ids, Map<String, String> labels, Candidate c, Map<String, String> evidence) {
        Set<String> owned = new HashSet<>(c.skillIds());
        List<SkillEvidence> out = new ArrayList<>();
        for (String id : ids) {
            String label = labels.getOrDefault(id, SkillRegistry.displayName(id));
            if (owned.contains(id)) {
                out.add(new SkillEvidence(id, label, SkillStatus.SUPPORTED, "skills"));
                continue;
            }
            String source = "";
            for (Map.Entry<String, String> e : evidence.entrySet()) {
                if (SkillRegistry.mentionedIn(e.getValue(), label)) {
                    source = e.getKey();
                    break;
                }
            }
            out.add(new SkillEvidence(id, label, source.isEmpty() ? SkillStatus.NOT_SHOWN : SkillStatus.SUPPORTED, source));
        }
        return out;
    }

    private static long supported(List<SkillEvidence> l) {
        return l.stream().filter(s -> s.status() == SkillStatus.SUPPORTED).count();
    }

    // ── responsibilities ─────────────────────────────────────────────────────

    private static Double responsibilityRatio(List<String> responsibilities, Candidate c, Map<String, String> evidence) {
        if (responsibilities == null || responsibilities.isEmpty()) return null;
        Set<String> words = new HashSet<>();
        for (String text : evidence.values()) words.addAll(significantWords(text));
        for (String id : c.skillIds()) words.addAll(significantWords(SkillRegistry.displayName(id)));
        int hit = 0;
        for (String r : responsibilities) {
            for (String w : significantWords(r)) {
                if (words.contains(w)) {
                    hit++;
                    break;
                }
            }
        }
        return hit / (double) responsibilities.size();
    }

    private static final Set<String> STOP = Set.of("about", "their", "which", "would", "should", "using", "within",
            "across", "other", "these", "those", "while", "teams", "team", "work", "working", "support", "ensure",
            "ability", "experience", "responsible", "related", "various", "including");

    private static Set<String> significantWords(String text) {
        Set<String> out = new HashSet<>();
        for (String w : SkillRegistry.words(text == null ? "" : text).split(" ")) {
            if (w.length() >= 5 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }

    // ── evidence text, grouped by where it came from ─────────────────────────

    private static Map<String, String> evidenceTexts(Candidate c) {
        StringBuilder exp = new StringBuilder(), proj = new StringBuilder(), course = new StringBuilder();
        for (Experience e : c.experience()) exp.append(' ').append(ExperienceEvaluator.text(e.getRole(), e.getDescription()));
        for (Project p : c.projects()) proj.append(' ').append(ExperienceEvaluator.text(p.getTitle(), p.getDescription()));
        for (String s : c.coursework()) course.append(' ').append(s);
        Map<String, String> m = new LinkedHashMap<>();
        m.put("experience", exp.toString());
        m.put("project", proj.toString());
        m.put("coursework", course.toString());
        return m;
    }
}
