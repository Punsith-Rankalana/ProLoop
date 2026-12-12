package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatRequest {

    /** Leave empty to start a new conversation. */
    private String sessionId;

    @NotBlank
    @Size(max = 2000)
    private String message;

    /** The vacancy the seeker is looking at in the UI, if any ("this job"). */
    private String selectedListingId;

    /** "PROFILE" or "CV". Empty keeps the choice already made in this conversation (default PROFILE). */
    @jakarta.validation.constraints.Size(max = 10)
    private String evidenceSource;

    /** The CV version to use when evidenceSource is CV. Must belong to the signed-in seeker. */
    @jakarta.validation.constraints.Size(max = 64)
    private String cvVersionId;
}
