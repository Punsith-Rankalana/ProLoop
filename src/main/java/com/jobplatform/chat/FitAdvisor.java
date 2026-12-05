package com.jobplatform.chat;

import com.jobplatform.matching.ExperienceEvaluator;
import com.jobplatform.matching.MatchCore;

import java.util.ArrayList;
import java.util.List;

/** Turns a MatchCore breakdown into "what is supported, what needs attention, what would strengthen the application". */
public final class FitAdvisor {

    private FitAdvisor() {
    }

    public record Item(String label, String detail) {
    }

    /** @param source where the evidence came from: "profile" now, a chosen CV version in a later phase */
    public record FitReport(String vacancyTitle, Integer score, boolean needsReview, String source,
                            List<Item> supported, List<Item> needsAttention, List<Item> couldStrengthen,
                            List<String> experience, List<String> notes) {
    }

    public static FitReport report(String vacancyTitle, MatchCore.Breakdown b, String source) {
        List<Item> supported = new ArrayList<>();
        List<Item> attention = new ArrayList<>();
        List<Item> strengthen = new ArrayList<>();

        for (MatchCore.SkillEvidence s : b.required()) {
            if (s.status() == MatchCore.SkillStatus.SUPPORTED) supported.add(new Item(s.label(), where(s.source())));
            else attention.add(new Item(s.label(), SkillAdvice.advice(s.id(), s.label(), true)));
        }
        for (MatchCore.SkillEvidence s : b.preferred()) {
            if (s.status() == MatchCore.SkillStatus.SUPPORTED) supported.add(new Item(s.label() + " (preferred)", where(s.source())));
            else strengthen.add(new Item(s.label(), SkillAdvice.advice(s.id(), s.label(), false)));
        }
        return new FitReport(vacancyTitle, b.score(), b.needsReview(), source, supported, attention, strengthen,
                experienceAdvice(b.experience()), b.notes());
    }

    private static String where(String source) {
        return switch (source) {
            case "skills" -> "on your skills list";
            case "experience" -> "shown in your work history";
            case "project" -> "shown in your projects";
            case "coursework" -> "shown in your coursework";
            default -> "shown on your profile";
        };
    }

    static List<String> experienceAdvice(ExperienceEvaluator.Result e) {
        int needMonths = e.requiredMonths();
        return switch (e.status()) {
            case NO_REQUIREMENT -> List.of();
            case MET -> List.of("Your relevant experience meets the minimum.");
            case MET_BY_PROJECTS -> List.of("This is an entry-level role, so your relevant projects and coursework count. Keep them described clearly.");
            case SHORT -> List.of("The role asks for " + months(needMonths) + " of relevant experience. Your dated relevant work adds up to "
                    + months(e.relevantMonths()) + ". Only work related to this role counts. Add projects that show the same kind of work.");
            case UNVERIFIED -> List.of("We could not verify relevant experience. Add start and end dates to your work history, for example "
                    + "\"Jan 2023 - Mar 2024\", and describe what you did.");
        };
    }

    private static String months(int m) {
        if (m % 12 == 0) return (m / 12) + (m == 12 ? " year" : " years");
        return m + " months";
    }
}
