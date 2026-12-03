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

    // ── Embeddings (search) ───────────────────────────────────────────────────

    private String embeddingModel = "gemini-embedding-001";

    /** Google recommends 768, 1536 or 3072. 768 keeps the MongoDB documents small. */
    private int embeddingDimensions = 768;

    /** Connect and read timeout for each embedding call. */
    private int timeoutSeconds = 8;

    // ── Chat agent ────────────────────────────────────────────────────────────

    /**
     * Gemini model used by the chat agent. Google retires and renames models often
     * (gemini-2.5-flash is scheduled to shut down on 1 December 2026), so check
     * https://ai.google.dev/gemini-api/docs/deprecations and override this in
     * application.yml (app.ai.chat-model) rather than editing code.
     */
    private String chatModel = "gemini-3.8-flash";

    /** Chat calls can take longer because the model may think before answering. */
    private int chatTimeoutSeconds = 90;

    /**
     * How hard Gemini 3 models think before answering: minimal, low, medium or high.
     * They think a lot by default, which made chat replies take over 40 seconds, so the default is "low".
     * Set it to an empty string to send nothing (for models that do not support the setting).
     */
    private String chatThinkingLevel = "low";

    /** Includes the model's thinking tokens, so keep it generous. */
    private int chatMaxOutputTokens = 4096;

    /** Maximum tool-calling rounds the agent may take per user message. */
    private int maxToolSteps = 5;

    /** How many of the user's most recent questions are kept in a session's history. */
    private int maxHistoryTurns = 10;

    private int maxMessageChars = 2000;

    // ── Search behaviour ──────────────────────────────────────────────────────

    /**
     * Raw cosine similarity at or below this counts as "not related" (relevance 0).
     * These two numbers are starting guesses: tune them after looking at the
     * "similarity" values the search endpoint returns for your real data.
     */
    private double semanticFloor = 0.55;

    /** Raw cosine similarity at or above this counts as a perfect semantic match (relevance 1). */
    private double semanticCeiling = 0.85;

    /** AI searches and chat messages allowed per user per minute (each is a paid or quota-limited API call). */
    private int rateLimitPerMinute = 20;

    private int maxQueryLength = 500;

    // ── Cost controls ─────────────────────────────────────────────────────────
    /** "Fill from description": longest description sent to the model. */
    private int extractionMaxDescriptionChars = 8000;
    /** Bulk embedding of existing data is off by default. Normal search and saving never call the embedding API. */
    private boolean bulkReindexEnabled = false;
    /** Upper bound of items embedded by one reindex request, even when the caller asks for more. */
    private int reindexMaxItemsPerRun = 100;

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
