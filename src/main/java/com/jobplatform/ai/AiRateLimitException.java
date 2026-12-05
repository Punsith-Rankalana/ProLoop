package com.jobplatform.ai;

/** The user is over the per-minute limit for AI calls. Maps to HTTP 429. */
public class AiRateLimitException extends RuntimeException {
    public AiRateLimitException(String message) {
        super(message);
    }
}
