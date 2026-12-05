package com.jobplatform.chat;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the common messages without any AI: asking for matches, internships, a fit check, what to improve, and
 * follow-ups like "show me part-time roles" or "remote only". Anything it cannot place is UNKNOWN, and only then may the
 * caller spend one AI call on interpretation.
 */
public final class IntentRules {

    private static final Pattern ORDINAL = Pattern.compile(
            " (first|1st|second|2nd|third|3rd|fourth|4th|fifth|5th|top|number [1-9]|no [1-9]|# ?[1-9]) ");
    private static final Pattern DIGIT = Pattern.compile("[1-9]");

    private IntentRules() {
    }

    public static Intent parse(String message) {
        String m = normalize(message);
        if (m.isBlank()) return Intent.of(Intent.Kind.HELP);

        Integer ordinal = ordinal(m);

        if (any(m, " improve ", " what am i missing ", " missing for ", " what should i learn", " what should i add",
                " what should i work on", " get better ", " get ready ", " skills gap ", " close the gap",
                " how do i qualify ", " what do i need ")) {
            return withOrdinal(Intent.Kind.IMPROVE, ordinal);
        }
        if (any(m, " check my fit ", " my fit ", " am i a good fit", " am i fit", " do i qualify ", " do i fit ",
                " how well do i match", " how well do i fit", " good fit ", " am i suitable ")) {
            return withOrdinal(Intent.Kind.CHECK_FIT, ordinal);
        }

        boolean clear = any(m, " clear filters ", " reset filters ", " remove filters ", " remove all filters ",
                " no filters ", " any work mode ", " show everything ", " start over ", " clear all ");
        Sector sector = sector(m);
        EmploymentType hours = hours(m);
        WorkMode mode = workMode(m);
        boolean filterWords = clear || sector != null || hours != null || mode != null;
        boolean findWords = any(m, " match", " find ", " show ", " recommend", " suggest", " looking for ", " what jobs ",
                " what internships ", " what roles ", " which jobs ", " roles ", " vacanc", " opportunit", " openings ",
                " jobs ", " job ", " internships ", " internship ", " work ", " list ");

        if (filterWords || findWords) {
            Intent.Kind kind = findWords ? Intent.Kind.FIND : Intent.Kind.REFINE;
            return new Intent(kind, sector, hours, mode, null, clear, null);
        }
        if (ordinal != null && m.trim().split(" ").length <= 6) {
            return withOrdinal(Intent.Kind.SELECT, ordinal);
        }
        if (any(m, " hello ", " hi ", " hey ", " help ", " what can you do ", " thanks ", " thank you ")) {
            return Intent.of(Intent.Kind.HELP);
        }
        return Intent.of(Intent.Kind.UNKNOWN);
    }

    // ── pieces ───────────────────────────────────────────────────────────────

    private static Sector sector(String m) {
        if (any(m, " jobs only ", " only jobs ", " just jobs ", " no internships ", " not internships ", " without internships ")) {
            return Sector.JOB;
        }
        if (any(m, " freelance ", " freelancing ", " freelancer ", " gigs ")) return Sector.FREELANCING;
        boolean internship = any(m, " internship ", " internships ", " intern ", " interns ");
        boolean job = any(m, " job ", " jobs ");
        // "jobs or internships" asks for both, so no sector filter.
        return internship && !job ? Sector.INTERNSHIP : null;
    }

    private static EmploymentType hours(String m) {
        if (any(m, " part time ", " parttime ")) return EmploymentType.PART_TIME;
        if (any(m, " full time ", " fulltime ")) return EmploymentType.FULL_TIME;
        return null;
    }

    private static WorkMode workMode(String m) {
        if (any(m, " hybrid ")) return WorkMode.HYBRID;
        if (any(m, " on site ", " onsite ", " in office ", " in person ")) return WorkMode.ON_SITE;
        if (any(m, " remote ", " work from home ", " wfh ")) return WorkMode.REMOTE;
        return null;
    }

    private static Integer ordinal(String m) {
        Matcher o = ORDINAL.matcher(m);
        if (!o.find()) return null;
        String w = o.group(1);
        if (w.startsWith("first") || w.startsWith("1st") || w.equals("top")) return 1;
        if (w.startsWith("second") || w.startsWith("2nd")) return 2;
        if (w.startsWith("third") || w.startsWith("3rd")) return 3;
        if (w.startsWith("fourth") || w.startsWith("4th")) return 4;
        if (w.startsWith("fifth") || w.startsWith("5th")) return 5;
        Matcher d = DIGIT.matcher(w);
        return d.find() ? Integer.parseInt(d.group()) : null;
    }

    private static Intent withOrdinal(Intent.Kind kind, Integer ordinal) {
        return new Intent(kind, null, null, null, null, false, ordinal);
    }

    private static boolean any(String m, String... needles) {
        for (String n : needles) {
            if (m.contains(n)) return true;
        }
        return false;
    }

    /** Lower case, punctuation to spaces, padded so " word " tests match whole words. */
    static String normalize(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.ROOT).replace("-", " ").replaceAll("[^a-z0-9#]+", " ").trim();
        return t.isEmpty() ? "" : " " + t + " ";
    }
}
