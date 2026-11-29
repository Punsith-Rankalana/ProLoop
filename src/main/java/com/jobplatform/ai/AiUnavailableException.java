package com.jobplatform.ai;

/** Thrown when the AI provider is not configured, unreachable, or rejects a request. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
