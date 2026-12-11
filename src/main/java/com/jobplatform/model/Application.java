package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "applications")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "listing_seeker_unique", def = "{'listingId': 1, 'seekerId': 1}", unique = true)
public class Application {

    @Id
    private String id;

    private String listingId;

    /** Denormalised — avoids extra lookup when company queries by listing. */
    private String companyId;

    private String seekerId;

    private String coverNote;

    /** Score computed at application time so sorting is cheap. */
    private int matchScore;

    private List<String> matchedSkills;

    @Builder.Default
    private ApplicationStatus status = ApplicationStatus.PENDING;

    /** Sort key so shortlisted applicants come first: SHORTLISTED 0, PENDING 1, REJECTED 2. Kept in step with status. */
    @Builder.Default
    private int statusRank = 1;

    /** CV the seeker had when applying. The file is never deleted or replaced, so this stays valid after later edits. */
    private String cvFileKey;

    private String cvOriginalName;

    /** The CV version submitted. Set once at apply time and never changed: later edits create new versions. */
    private String cvVersionId;
    private int cvVersionNumber;

    /** ScoreStatus name: CURRENT, PENDING_REFRESH, PENDING_CV, NEEDS_REVIEW or LEGACY. */
    private String scoreStatus;
    /** Criteria version of the listing that matchScore was calculated against. */
    private int scoreCriteriaVersion;
    /** AnalysisBuilder.SCORING_VERSION that produced matchScore. A score of another scoring version is not current. */
    private int scoreScoringVersion;

    @CreatedDate
    private Instant appliedAt;

    @LastModifiedDate
    private Instant updatedAt;
}
