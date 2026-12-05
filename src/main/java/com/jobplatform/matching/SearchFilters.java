package com.jobplatform.matching;

import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Explicit seeker filters. Every one is a HARD filter: a vacancy that does not state a matching value (including one that
 * states nothing) is left out, so "remote only" never shows a role of unknown work mode. Softer preferences, such as a
 * favourite sector or living in the same city, only change the ranking.
 */
public record SearchFilters(Sector sector, EmploymentType employmentType, WorkMode workMode, JobCategory category) {

    public static SearchFilters none() {
        return new SearchFilters(null, null, null, null);
    }

    /** Human-readable names of the filters that are on, in the order they are offered for removal. */
    public List<String> active() {
        List<String> out = new ArrayList<>();
        if (workMode != null) out.add("workMode");
        if (employmentType != null) out.add("employmentType");
        if (category != null) out.add("category");
        if (sector != null) out.add("sector");
        return out;
    }

    public SearchFilters without(String name) {
        return switch (name) {
            case "workMode" -> new SearchFilters(sector, employmentType, null, category);
            case "employmentType" -> new SearchFilters(sector, null, workMode, category);
            case "category" -> new SearchFilters(sector, employmentType, workMode, null);
            case "sector" -> new SearchFilters(null, employmentType, workMode, category);
            default -> this;
        };
    }
}
