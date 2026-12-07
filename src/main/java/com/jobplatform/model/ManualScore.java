package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Points a recruiter awarded to one open-ended answer. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManualScore {
    private int questionIndex;
    private int points;
    private String comment;
}
