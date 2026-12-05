package com.jobplatform.chat;

import com.jobplatform.matching.SearchFilters;
import com.jobplatform.model.EmploymentType;
import com.jobplatform.model.JobCategory;
import com.jobplatform.model.Sector;
import com.jobplatform.model.WorkMode;

/**
 * What the seeker wants, with any filter changes. Filter fields are null when the message did not mention them, so a
 * follow-up such as "part-time only" changes one filter and keeps the rest.
 */
public record Intent(Kind kind, Sector sector, EmploymentType employmentType, WorkMode workMode, JobCategory category,
                     boolean clearFilters, Integer ordinal) {

    public enum Kind {
        /** Show matching vacancies. */
        FIND,
        /** Same search with changed filters. */
        REFINE,
        CHECK_FIT,
        IMPROVE,
        /** "the second one": pick a vacancy from the last results. */
        SELECT,
        HELP,
        UNKNOWN
    }

    public static Intent of(Kind kind) {
        return new Intent(kind, null, null, null, null, false, null);
    }

    /** Applies this message's filter changes on top of the current filters. Everything not mentioned is kept. */
    public SearchFilters applyTo(SearchFilters current) {
        SearchFilters base = clearFilters || current == null ? SearchFilters.none() : current;
        return new SearchFilters(
                sector != null ? sector : base.sector(),
                employmentType != null ? employmentType : base.employmentType(),
                workMode != null ? workMode : base.workMode(),
                category != null ? category : base.category());
    }

    public boolean changesFilters() {
        return clearFilters || sector != null || employmentType != null || workMode != null || category != null;
    }
}
