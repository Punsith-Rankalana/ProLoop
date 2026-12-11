package com.jobplatform.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ChatActionRequest {

    public enum Action { FIND_MATCHES, FIND_INTERNSHIPS, CHECK_FIT }

    @NotNull
    private Action action;

    /** Leave empty to start a new conversation. */
    private String sessionId;

    /** The vacancy to check, for CHECK_FIT. When empty the chat uses the one already selected, or asks. */
    private String listingId;

    /** For CHECK_FIT: "PROFILE" or "CV". */
    private String evidenceSource;

    private String cvVersionId;
}
