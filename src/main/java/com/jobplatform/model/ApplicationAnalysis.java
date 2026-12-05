package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * The saved comparison of one application's CV version with one version of the vacancy's criteria. Unique per
 * (applicationId, cvVersionId, criteriaVersion, scoringVersion): the same work is never done twice, and an old result
 * is kept (not overwritten) when criteria change.
 */
@Document(collection = "application_analyses")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationAnalysis {
    @Id
    private String id;
    private String applicationId;
    private String listingId;
    private String cvVersionId;
    private int criteriaVersion;
    private int scoringVersion;
    /** Null when the CV could not be read. */
    private Integer percent;
    /** READY or NEEDS_REVIEW. */
    private String status;
    /** The full AnalysisBuilder.Result as JSON (requirements, excerpts, experience summary, reasons). */
    private String resultJson;
    @CreatedDate
    private Instant computedAt;
}
