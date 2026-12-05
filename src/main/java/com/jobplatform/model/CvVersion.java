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
 * One saved version of a seeker's CV. IMMUTABLE: it is only ever inserted. Editing the profile or uploading a new file
 * creates the next version; an application points at one version for good. Unique per (seekerId, version) and per
 * (seekerId, contentHash), so saving identical content twice returns the existing version.
 */
@Document(collection = "cv_versions")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CvVersion {

    public static final String BUILDER = "BUILDER";
    public static final String UPLOAD = "UPLOAD";

    @Id
    private String id;
    private String seekerId;
    private int version;
    /** BUILDER or UPLOAD. */
    private String source;
    private String label;
    private String contentHash;
    /** UPLOAD: private file key and display name. */
    private String fileKey;
    private String originalName;
    /** BUILDER: the snapshot taken when the version was created. */
    private CvContent content;
    @CreatedDate
    private Instant createdAt;
}
