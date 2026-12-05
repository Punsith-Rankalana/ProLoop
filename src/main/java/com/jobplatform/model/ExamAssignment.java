package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Gives one seeker access to one specific exam version for one vacancy.
 * Without an assignment a seeker can neither view nor submit the exam.
 * Unique per (listingId, seekerId): one assessment per candidate per vacancy.
 */
@Document(collection = "exam_assignments")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "listing_seeker_unique", def = "{'listingId': 1, 'seekerId': 1}", unique = true)
public class ExamAssignment {

    @Id
    private String id;

    /** The exact exam version the seeker was given. */
    private String examId;

    private int examVersion;

    private String listingId;

    private String companyId;

    private String seekerId;

    /** Null for assignments created from attempts that predate this feature. */
    private String applicationId;

    @Builder.Default
    private AssignmentStatus status = AssignmentStatus.ASSIGNED;

    /** "ASSIGNED_BY_RECRUITER" or "LEGACY_ATTEMPT" (created by the migration for pre-existing attempts). */
    private String source;

    @CreatedDate
    private Instant assignedAt;
}
