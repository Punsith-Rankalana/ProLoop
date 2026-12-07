package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * An exam being prepared. Drafts can be edited freely; nothing here can be assigned to anyone. Approving a draft copies it
 * into a NEW, immutable Exam version. Because assigned exams live only in "exams", editing a draft can never change an exam
 * a candidate has already been given.
 */
@Document(collection = "exam_drafts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamDraft {
    @Id
    private String id;
    private String companyId;
    private String listingId;
    private String title;
    private int timeLimitMinutes;
    private List<Question> questions;
    private GenerationParams params;
    /** AI or DUPLICATE. */
    private String source;
    private String sourceExamId;
    /** Same company + listing + same request = same fingerprint: the earlier draft is reused instead of generating again. */
    private String inputFingerprint;
    /** Plain-language notes, for example "The AI returned 8 of 10 questions". */
    private List<String> notes;
    /** True while an approval is in progress, so two clicks cannot create two exam versions. */
    private boolean approving;
    private String approvedExamId;
    private Instant approvedAt;
    @CreatedDate
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;
}
