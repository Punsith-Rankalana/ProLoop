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
 * The last successful "fill from description" result for one recruiter draft. Reused while the draft's title and
 * description (the fingerprint) and the extraction schema version are unchanged. Unique per (recruiterId, draftKey);
 * expires after 30 days. Holds only the validated suggestion, never the pasted description.
 */
@Document(collection = "listing_extractions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ListingExtraction {
    @Id
    private String id;
    private String recruiterId;
    private String draftKey;
    private String fingerprint;
    private int schemaVersion;
    private String suggestionJson;
    @CreatedDate
    private Instant createdAt;
}
