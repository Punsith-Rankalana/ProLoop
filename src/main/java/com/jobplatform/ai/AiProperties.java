package com.jobplatform.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Settings under the "app.ai" prefix in application.yml.
 *
 * Every field has a default. The only one you must set is the API key
 * (app.ai.api-key, normally filled from the GEMINI_API_KEY environment variable).
 * Without a key the app still runs and falls back to keyword matching.
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    // ── Provider ──────────────────────────────────────────────────────────────

    private String provider = "gemini";

    /** Read from the GEMINI_API_KEY environment variable. Never hard-code it. */
    private String apiKey = "";

    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";

    /** Embedding model name, from Google's embeddings docs. */
    private String embeddingModel = "gemini-embedding-001";

    /** Google recommends 768, 1536 or 3072. 768 keeps the MongoDB documents small. */
    private int embeddingDimensions = 768;

    /** Connect and read timeout for each Gemini call. */
    private int timeoutSeconds = 8;

    // ── Search behaviour ──────────────────────────────────────────────────────

    /**
     * Raw cosine similarity at or below this counts as "not related" (relevance 0).
     * These two numbers are starting guesses: tune them after looking at the
     * "similarity" values the search endpoint returns for your real data.
     */
    private double semanticFloor = 0.55;

    /** Raw cosine similarity at or above this counts as a perfect semantic match (relevance 1). */
    private double semanticCeiling = 0.85;

    /** AI searches allowed per user per minute (each one is a paid or quota-limited API call). */
    private int rateLimitPerMinute = 20;

    private int maxQueryLength = 500;

    /** Maximum tool-calling steps the chat agent may take per message (Phase 3). */
    private int maxToolSteps = 5;

    // ── Match score weights (total = 100) ─────────────────────────────────────

    /** Skill points when no semantic score is available. */
    private int skillsPoints = 60;

    /** Skill points from semantic similarity, when embeddings are available. */
    private int semanticSkillsPoints = 45;

    /** Skill points from exact / alias / typo-tolerant hits, used alongside semantic. */
    private int keywordSkillsPoints = 15;

    private int sectorPoints = 20;

    private int experiencePoints = 20;
}
