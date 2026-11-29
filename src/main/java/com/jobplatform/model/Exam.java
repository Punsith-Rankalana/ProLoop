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

    @Indexed(unique = true)
    private String listingId;

    private String companyId;

    private String title;

    private List<Question> questions;

    /** 0 = no time limit. */
    private int timeLimitMinutes;

    @CreatedDate
    private Instant createdAt;
}