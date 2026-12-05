package com.jobplatform.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One visible message. Holds plain text only: no prompts, no CV text, no tool traffic. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatTurn {
    /** "user" or "assistant". */
    private String role;
    private String text;
    private Instant at;
}
