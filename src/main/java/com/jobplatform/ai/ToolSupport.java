package com.jobplatform.ai;

import com.jobplatform.model.Listing;
import com.jobplatform.model.Sector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small helpers shared by the tools. */
public final class ToolSupport {

    private ToolSupport() {
    }

    public static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    // ── schema builders (Gemini expects upper-case type names) ────────────────

    public static Map<String, Object> schema(Map<String, Object> properties, String... required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "OBJECT");
        schema.put("properties", properties);
        if (required.length > 0) {
            schema.put("required", List.of(required));
        }
        return schema;
    }

    public static Map<String, Object> stringProp(String description) {
        return Map.of("type", "STRING", "description", description);
    }

    public static Map<String, Object> intProp(String description) {
        return Map.of("type", "INTEGER", "description", description);
    }

    public static Map<String, Object> sectorProp() {
        Map<String, Object> prop = new LinkedHashMap<>();
        prop.put("type", "STRING");
        prop.put("description", "Optional. Only look at one track.");
        prop.put("enum", List.of("JOB", "INTERNSHIP", "FREELANCING"));
        return prop;
    }

    // ── argument readers (the model's arguments are untrusted input) ──────────

    public static String stringArg(Map<String, Object> args, String name) {
        Object value = args == null ? null : args.get(name);
        return value == null ? "" : String.valueOf(value).trim();
    }

    public static int intArg(Map<String, Object> args, String name, int defaultValue, int min, int max) {
        Object value = args == null ? null : args.get(name);
        int result = defaultValue;
        if (value instanceof Number n) {
            result = n.intValue();
        } else if (value instanceof String s) {
            try {
                result = Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                result = defaultValue;
            }
        }
        return Math.max(min, Math.min(max, result));
    }

    /** The sector argument, or null if it is missing or not one of the known tracks. */
    public static Sector sectorArg(Map<String, Object> args) {
        String raw = stringArg(args, "sector");
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return Sector.valueOf(raw.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ── result builders ───────────────────────────────────────────────────────

    public static Map<String, Object> listingSummary(Listing listing, MatchScorer.MatchResult match) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", listing.getId());
        out.put("title", clip(listing.getTitle(), 120));
        out.put("company", clip(listing.getCompanyName(), 80));
        out.put("track", listing.getSector() == null ? null : listing.getSector().name());
        out.put("requiredSkills", listing.getRequiredSkills() == null ? List.of() : listing.getRequiredSkills());
        out.put("requiredYearsOfExperience", listing.getRequiredExperienceYears());
        out.put("matchScore", match.score());
        out.put("matchedSkills", match.matchedSkills());
        out.put("missingSkills", match.missingSkills());
        return out;
    }

    /** Turns ranked listings into a tool result and records them for the chat response. */
    public static Map<String, Object> listingsResult(SemanticMatchService.Outcome outcome, ToolContext context) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (SemanticMatchService.RankedListing ranked : outcome.results()) {
            items.add(listingSummary(ranked.listing(), ranked.match()));
            context.show(new ToolContext.ListingRef(
                    ranked.listing().getId(), ranked.listing().getTitle(),
                    ranked.listing().getCompanyName(), ranked.match().score()));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", outcome.mode());
        out.put("count", items.size());
        out.put("listings", items);
        if (items.isEmpty()) {
            out.put("note", "No open listing matched.");
        }
        return out;
    }
}
