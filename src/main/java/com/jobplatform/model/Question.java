package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Question {
    private String text;
    private List<String> options;
    /** Zero-based index of the correct option — never exposed to seekers. */
    private int correctOptionIndex;
}