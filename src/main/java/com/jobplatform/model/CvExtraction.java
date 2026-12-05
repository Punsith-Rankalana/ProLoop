package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * What was read from one CV version, cached so each version is read once. Also the job record for background reading:
 * PENDING -> RUNNING -> READY, or UNREADABLE (no text could be read) / FAILED (gave up after retries). Unique per cvVersionId.
 */
@Document(collection = "cv_extractions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvExtraction {

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String READY = "READY";
    public static final String UNREADABLE = "UNREADABLE";
    public static final String FAILED = "FAILED";

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_ATTEMPTS = 3;

    @Id
    private String id;
    private String cvVersionId;
    private String seekerId;
    /** Same bytes / same content: another version of the same seeker reuses this result. */
    private String contentHash;
    private String status;
    private boolean readable;
    /** true when work history and projects were read in detail (builder data, or a validated AI reading). */
    private boolean enriched;
    private CvContent content;
    private List<String> uncertainFields;
    private int attempts;
    /** When the next background attempt may start. Null: nothing is scheduled. */
    private Instant nextAttemptAt;
    private Instant startedAt;
    private int schemaVersion;
    private Instant updatedAt;
}
