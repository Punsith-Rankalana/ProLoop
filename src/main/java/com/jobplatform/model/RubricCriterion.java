package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One line of a marking rubric: what to look for and how many points it is worth. Recruiter-only. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RubricCriterion {
    private String criterion;
    private int points;
}
