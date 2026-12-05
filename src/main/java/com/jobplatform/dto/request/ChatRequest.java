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
}
