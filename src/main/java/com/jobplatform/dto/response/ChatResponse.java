package com.jobplatform.dto.response;

import java.util.List;

/**
 * @param sessionId send this back with the next message to continue the conversation
 * @param listings  listings the assistant looked at, so the UI can show clickable cards
 */
public record ChatResponse(String sessionId, String reply, List<ListingCard> listings, List<String> toolsUsed) {

    public record ListingCard(String id, String title, String companyName, Integer matchScore) {
    }
}
