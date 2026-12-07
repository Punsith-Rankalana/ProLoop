package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "exams")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Exam {

    @Id
    private String id;

    /** Not unique: each edit creates a new version. Compound index (listingId, version) is created by the migration runner. */
    @Indexed
    private String listingId;

    private String companyId;

    /** 1, 2, 3... Versions are immutable once saved; an edit creates the next one. */
    @Builder.Default
    private int version = 1;

    private String title;

    private List<Question> questions;

    /** 0 = no time limit. */
    private int timeLimitMinutes;

    /** MANUAL, AI_GENERATED or DUPLICATE. Informational. */
    private String source;
    private String duplicatedFromExamId;
    private String draftId;

    @CreatedDate
    private Instant createdAt;
}