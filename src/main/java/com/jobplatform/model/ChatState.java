package com.jobplatform.model;

import com.jobplatform.matching.SearchFilters;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** What the chat remembers between messages: current filters, the chosen vacancy, and the last results shown. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatState {
    private Sector sector;
    private EmploymentType employmentType;
    private WorkMode workMode;
    private JobCategory category;
    /** The vacancy the seeker is asking about ("this job"). */
    private String selectedListingId;
    /** What "check my fit" compares against: PROFILE (default) or CV. Only changes when the seeker chooses. */
    private String evidenceSource;
    /** The exact CV version used when evidenceSource is CV. */
    private String cvVersionId;
    /** Listing ids of the last results, in the order shown, so "the second one" can be resolved. */
    @Builder.Default
    private List<String> lastResultIds = new ArrayList<>();

    public SearchFilters filters() {
        return new SearchFilters(sector, employmentType, workMode, category);
    }

    public void setFilters(SearchFilters f) {
        this.sector = f.sector();
        this.employmentType = f.employmentType();
        this.workMode = f.workMode();
        this.category = f.category();
    }
}
