package com.jobplatform.matching;

import com.jobplatform.model.WorkMode;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Can this person take the role where they live? Pure rules, used both to build the query and to double-check results. */
public final class LocationRules {

    public enum Fit {
        ELIGIBLE,
        NOT_ELIGIBLE,
        /** The vacancy or the seeker does not say where: shown, but marked "location not checked". */
        UNKNOWN
    }

    /** Words recruiters use for "no location limit" in an eligible-locations list. */
    public static final Set<String> ANYWHERE = Set.of("worldwide", "anywhere", "global", "any", "all countries");

    private LocationRules() {
    }

    public static Fit check(WorkMode mode, List<String> eligibleLocations, String officeCountry, String seekerCountry) {
        if (mode == null) return Fit.UNKNOWN;
        String country = norm(seekerCountry);
        switch (mode) {
            case REMOTE:
                if (eligibleLocations == null || eligibleLocations.stream().allMatch(s -> norm(s).isEmpty())) return Fit.ELIGIBLE;
                if (country.isEmpty()) return Fit.UNKNOWN;
                for (String loc : eligibleLocations) {
                    String l = norm(loc);
                    if (l.equals(country) || ANYWHERE.contains(l)) return Fit.ELIGIBLE;
                }
                return Fit.NOT_ELIGIBLE;
            case ON_SITE:
            case HYBRID:
                if (norm(officeCountry).isEmpty() || country.isEmpty()) return Fit.UNKNOWN;
                return norm(officeCountry).equals(country) ? Fit.ELIGIBLE : Fit.NOT_ELIGIBLE;
            default:
                return Fit.UNKNOWN;
        }
    }

    public static boolean sameCity(String officeCity, String seekerCity) {
        return !norm(officeCity).isEmpty() && norm(officeCity).equals(norm(seekerCity));
    }

    static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
