package com.jobplatform.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Builds and reads Gemini generateContent JSON as plain maps and lists.
 * No HTTP and no JSON library here, so all of it can be tested on its own.
 *
 * Field names follow the Gemini API: contents / parts / functionCall / functionResponse /
 * thoughtSignature. The model's own parts are copied through untouched.
 */
final class GeminiPayloads {

    private GeminiPayloads() {
    }

    record Parsed(Map<String, Object> message, String text, List<LlmClient.ToolCall> toolCalls,
                  String finishReason, String blockReason) {
    }

    static Map<String, Object> userText(String text) {
        return message("user", textParts(text));
    }

    static Map<String, Object> modelText(String text) {
        return message("model", textParts(text));
    }

    /** One user message carrying every tool result, in the same order as the calls. */
    static Map<String, Object> toolResults(List<LlmClient.ToolResult> results) {
        List<Object> parts = new ArrayList<>();
        for (LlmClient.ToolResult result : results) {
            Map<String, Object> response = new LinkedHashMap<>();
            if (result.call().id() != null) {
                response.put("id", result.call().id());
            }
            response.put("name", result.call().name());
            response.put("response", asResponseObject(result.data()));
            parts.add(Map.of("functionResponse", response));
        }
        return message("user", parts);
    }

    static Map<String, Object> request(String systemPrompt, List<Map<String, Object>> contents,
                                       List<LlmClient.ToolSpec> tools, int maxOutputTokens,
                                       String thinkingLevel) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))));
        body.put("contents", contents);

        if (!tools.isEmpty()) {
            List<Object> declarations = new ArrayList<>();
            for (LlmClient.ToolSpec tool : tools) {
                Map<String, Object> declaration = new LinkedHashMap<>();
                declaration.put("name", tool.name());
                declaration.put("description", tool.description());
                if (tool.parameters() != null && !tool.parameters().isEmpty()) {
                    declaration.put("parameters", tool.parameters());
                }
                declarations.add(declaration);
            }
            body.put("tools", List.of(Map.of("functionDeclarations", declarations)));
        }

        // No temperature or other sampling settings: Google is deprecating them on newer models.
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("maxOutputTokens", maxOutputTokens);
        if (thinkingLevel != null && !thinkingLevel.isBlank()) {
            // Gemini 3 thinks a lot by default, which made chat replies very slow. "low" keeps them fast.
            generationConfig.put("thinkingConfig", Map.of("thinkingLevel", thinkingLevel.trim().toLowerCase()));
        }
        body.put("generationConfig", generationConfig);
        return body;
    }

    static Parsed parse(Map<String, Object> response) {
        String blockReason = text(asMap(response.get("promptFeedback")), "blockReason");
        List<Object> candidates = asList(response.get("candidates"));
        if (candidates.isEmpty()) {
            return new Parsed(null, "", List.of(), null, blockReason);
        }

        Map<String, Object> candidate = asMap(candidates.get(0));
        String finishReason = text(candidate, "finishReason");
        Map<String, Object> content = asMap(candidate.get("content"));
        List<Object> parts = asList(content.get("parts"));
        if (parts.isEmpty()) {
            return new Parsed(null, "", List.of(), finishReason, blockReason);
        }

        StringBuilder visible = new StringBuilder();
        List<LlmClient.ToolCall> calls = new ArrayList<>();
        for (Object raw : parts) {
            Map<String, Object> part = asMap(raw);
            if (Boolean.TRUE.equals(part.get("thought"))) {
                continue;
            }
            if (part.get("text") instanceof String s) {
                visible.append(s);
            }
            Map<String, Object> call = asMap(part.get("functionCall"));
            if (!call.isEmpty()) {
                Object id = call.get("id");
                calls.add(new LlmClient.ToolCall(
                        id == null ? null : String.valueOf(id),
                        text(call, "name"),
                        asMap(call.get("args"))));
            }
        }

        Map<String, Object> message = new LinkedHashMap<>(content);
        message.put("role", "model");
        return new Parsed(message, visible.toString().trim(), calls, finishReason, blockReason);
    }

    static boolean startsUserTurn(Map<String, Object> message) {
        if (!"user".equals(message.get("role"))) {
            return false;
        }
        for (Object raw : asList(message.get("parts"))) {
            if (asMap(raw).get("text") instanceof String) {
                return true;
            }
        }
        return false;
    }

    static Optional<LlmClient.DisplayMessage> display(Map<String, Object> message) {
        String role = text(message, "role");
        StringBuilder visible = new StringBuilder();
        for (Object raw : asList(message.get("parts"))) {
            Map<String, Object> part = asMap(raw);
            if (part.containsKey("functionCall") || part.containsKey("functionResponse")) {
                return Optional.empty();
            }
            if (!Boolean.TRUE.equals(part.get("thought")) && part.get("text") instanceof String s) {
                visible.append(s);
            }
        }
        String shown = visible.toString().trim();
        if (shown.isEmpty()) {
            return Optional.empty();
        }
        if ("user".equals(role)) {
            return Optional.of(new LlmClient.DisplayMessage("user", shown));
        }
        if ("model".equals(role)) {
            return Optional.of(new LlmClient.DisplayMessage("assistant", shown));
        }
        return Optional.empty();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static Map<String, Object> message(String role, List<Object> parts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("parts", parts);
        return m;
    }

    private static List<Object> textParts(String text) {
        return List.of(Map.of("text", text));
    }

    /** functionResponse.response must be a JSON object, so wrap anything else. */
    @SuppressWarnings("unchecked")
    private static Object asResponseObject(Object data) {
        if (data instanceof Map<?, ?>) {
            return data;
        }
        return Map.of("result", data == null ? "" : data);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : Map.of();
    }

    @SuppressWarnings("unchecked")
    static List<Object> asList(Object value) {
        return value instanceof List<?> ? (List<Object>) value : List.of();
    }

    private static String text(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v == null ? null : String.valueOf(v);
    }
}
