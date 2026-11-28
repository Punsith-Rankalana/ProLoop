package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Embedded document - one entry in a seeker's work history. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Experience {
    private String role;
    private String organization;
    private String duration;
    private String description;
}