package com.jobplatform.ai;

/**
 * Turns text into a vector so that similar meanings sit close together.
 * Swap the implementation (Gemini, OpenAI, a local model) without touching callers.
 */
public interface EmbeddingService {

    /** True when an API key is configured. When false, callers fall back to keyword matching. */
    boolean isEnabled();

    String modelName();

    int dimensions();

    /**
     * @return a unit-length vector with dimensions() values
     * @throws AiUnavailableException if the provider is not configured, unreachable, or rejects the call
     */
    double[] embed(String text);
}
