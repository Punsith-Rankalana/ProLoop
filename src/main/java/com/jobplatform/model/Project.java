package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Embedded document - one portfolio project. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Project {
    private String title;
    private String description;
    private String link;
}
