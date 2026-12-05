package com.jobplatform.matching;

import com.jobplatform.matching.ExperienceEvaluator.Result;

import java.util.ArrayList;
import java.util.List;

/** Short, plain explanations built from a MatchCore breakdown. The chatbot and the CV review reuse these lines. */
public final class MatchExplainer {

    private MatchExplainer() {
    }

    public static List<String> lines(MatchCore.Breakdown b, LocationRules.Fit location) {
        List<String> out = new ArrayList<>();

        if (b.required().isEmpty()) {
            out.add(MatchCore.NO_REQUIRED_SKILLS);
        } else {
            List<String> have = b.supportedRequired();
            out.add("You show " + have.size() + " of " + b.required().size() + " required skills"
                    + (have.isEmpty() ? "" : " (" + String.join(", ", have) + ")"));
            if (!b.notShownRequired().isEmpty()) {
                out.add("Not shown on your profile yet: " + String.join(", ", b.notShownRequired()));
            }
        }
        if (!b.preferred().isEmpty() && !b.supportedPreferred().isEmpty()) {
            out.add("Preferred skills you show: " + String.join(", ", b.supportedPreferred()));
        }
        experienceLine(b.experience()).ifPresent(out::add);

        if (location == LocationRules.Fit.UNKNOWN) {
            out.add("Location not checked. Add your country to your profile");
        }
        return out;
    }

    private static java.util.Optional<String> experienceLine(Result e) {
        return switch (e.status()) {
            case NO_REQUIREMENT -> java.util.Optional.empty();
            case MET -> java.util.Optional.of("Relevant experience: " + years(e.relevantMonths()) + " (needs " + years(e.requiredMonths()) + ")");
            case MET_BY_PROJECTS -> java.util.Optional.of("Entry-level role: your relevant projects or coursework count");
            case SHORT -> java.util.Optional.of("Relevant experience: " + years(e.relevantMonths()) + ", the role asks for " + years(e.requiredMonths()));
            case UNVERIFIED -> java.util.Optional.of("We could not verify relevant experience. Add dates to your work history");
        };
    }

    static String years(int months) {
        if (months % 12 == 0) return months / 12 + (months == 12 ? " year" : " years");
        return months + " months";
    }
}
