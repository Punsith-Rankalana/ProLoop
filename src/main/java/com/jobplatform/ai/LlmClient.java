package com.jobplatform.ai;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A chat model that can call tools. Gemini today; OpenAI or Claude could be added later.
 *
 * Messages are opaque JSON strings in the provider's own format. The agent only stores and
 * replays them and never looks inside. That matters for Gemini 3, which requires the model's
 * own messages (including their thought signatures) to be sent back exactly as received.
 */
public interface LlmClient {

    /** True when an API key is configured. */
    boolean isEnabled();

    /** A user message holding plain text. */
    String userText(String text);

    /** A model message holding plain text (used for fallback replies). */
    String modelText(String text);

    /** A message that returns tool results to the model. */
    String toolResults(List<ToolResult> results);

    /**
     * @param history   all messages so far, oldest first, ending with a user message
     * @param tools     tools the model may call; empty means it must answer in text
     * @throws AiUnavailableException if the provider is not configured, unreachable, or rejects the call
     */
    LlmReply generate(String systemPrompt, List<String> history, List<com.jobplatform.ai.LlmClient.ToolSpec> tools);

    /** True for a user message that contains new text (the start of a turn). */
    boolean startsUserTurn(String message);

    /** The visible text of a message, or empty for tool calls and tool results. */
    Optional<DisplayMessage> display(String message);

    /** @param parameters JSON-schema style description of the arguments; empty if there are none */
    record ToolSpec(String name, String description, Map<String, Object> parameters) {
    }

    /** @param id provider call id, or null if the provider does not send one */
    record ToolCall(String id, String name, Map<String, Object> args) {
    }

    record ToolResult(ToolCall call, Object data) {
    }

    /**
     * @param message     the model's message as JSON to store in history, or null if it was empty
     * @param text        the visible text, possibly empty
     * @param blockReason why the provider refused the prompt, or null
     */
    record LlmReply(String message, String text, List<ToolCall> toolCalls, String finishReason, String blockReason) {
    }

    /** @param role "user" or "assistant" */
    record DisplayMessage(String role, String text) {
    }
}
