package com.jobplatform.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Who the tools are running for. The user id comes from the login token, never from the model,
 * so the model cannot ask about anyone else's profile.
 *
 * Also collects the listings the tools showed, so the chat response can offer clickable cards.
 */
public final class ToolContext {

    private static final int MAX_SHOWN = 10;

    public record ListingRef(String id, String title, String companyName, Integer matchScore) {
    }

    private final String userId;
    private final Map<String, ListingRef> shown = new LinkedHashMap<>();

    public ToolContext(String userId) {
        this.userId = userId;
    }

    public String userId() {
        return userId;
    }

    public void show(ListingRef ref) {
        if (ref.id() != null && shown.size() < MAX_SHOWN) {
            shown.putIfAbsent(ref.id(), ref);
        }
    }

    public List<ListingRef> shownListings() {
        return new ArrayList<>(shown.values());
    }
}
