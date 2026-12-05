package com.jobplatform.cv;

import com.jobplatform.skills.SkillRegistry;

import java.util.*;

/**
 * Finds registered skills in free CV text and keeps the sentence each one appeared in as a supporting excerpt.
 * Deterministic, no AI. Skills whose names are everyday words (Go, Excel, Swift...) are not guessed from prose.
 */
public final class CvSkillScanner {

    static final int MAX_EXCERPT = 200;
    static final int MAX_TEXT = 60_000;

    private CvSkillScanner() {
    }

    public record Scan(List<String> skillIds, Map<String, String> excerpts) {
    }

    public static Scan scan(String text) {
        List<String> ids = new ArrayList<>();
        Map<String, String> excerpts = new LinkedHashMap<>();
        if (text == null || text.isBlank()) return new Scan(ids, excerpts);

        String limited = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        List<String> segments = segments(limited);
        for (String id : SkillRegistry.knownIds()) {
            if (SkillRegistry.isAmbiguous(id)) continue;
            String label = SkillRegistry.displayName(id);
            for (String seg : segments) {
                if (SkillRegistry.mentionedIn(seg, label)) {
                    ids.add(id);
                    excerpts.put(id, clip(seg));
                    break;
                }
            }
        }
        return new Scan(ids, excerpts);
    }

    static List<String> segments(String text) {
        List<String> out = new ArrayList<>();
        for (String part : text.split("(?<=[.!?])\\s+|[\\r\\n]+|\\u2022|;|\\|")) {
            String t = part.trim();
            if (t.length() >= 3) out.add(t);
        }
        return out;
    }

    static String clip(String s) {
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > MAX_EXCERPT ? t.substring(0, MAX_EXCERPT - 1) + "\u2026" : t;
    }
}
