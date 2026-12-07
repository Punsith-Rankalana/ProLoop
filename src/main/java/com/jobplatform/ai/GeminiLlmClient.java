package com.jobplatform.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Talks to Gemini's generateContent endpoint:
 *   POST {baseUrl}/models/{model}:generateContent   with header x-goog-api-key
 *
 * The request and reply shapes live in GeminiPayloads. This class only adds JSON text
 * conversion and HTTP. The API key is only ever sent in the header and is never logged.
 */
@Slf4j
@Service
@Profile("!mock-ai")
public class GeminiLlmClient implements LlmClient {

    private static final int MAX_ATTEMPTS = 3;
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<Map<String, Object>>() {
    };
    private static final ParameterizedTypeReference<Map<String, Object>> RESPONSE_TYPE =
            new ParameterizedTypeReference<Map<String, Object>>() {
            };

    private final AiProperties props;
    private final ObjectMapper mapper;
    private final RestClient http;

    public GeminiLlmClient(AiProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(1, props.getChatTimeoutSeconds()) * 1000;
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.http = RestClient.builder()
                .baseUrl(props.getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    @Override
    public boolean isEnabled() {
        return props.getApiKey() != null && !props.getApiKey().isBlank();
    }

    @Override
    public String userText(String text) {
        return write(GeminiPayloads.userText(text));
    }

    @Override
    public String modelText(String text) {
        return write(GeminiPayloads.modelText(text));
    }

    @Override
    public String toolResults(List<ToolResult> results) {
        return write(GeminiPayloads.toolResults(results));
    }

    @Override
    public boolean startsUserTurn(String message) {
        return GeminiPayloads.startsUserTurn(read(message));
    }

    @Override
    public Optional<DisplayMessage> display(String message) {
        return GeminiPayloads.display(read(message));
    }

    @Override
    public LlmReply generate(String systemPrompt, List<String> history, List<ToolSpec> tools) {
        if (!isEnabled()) {
            throw new AiUnavailableException("GEMINI_API_KEY is not configured");
        }

        List<Map<String, Object>> contents = new ArrayList<>();
        for (String message : history) {
            contents.add(read(message));
        }
        Map<String, Object> body = GeminiPayloads.request(
                systemPrompt, contents, tools, props.getChatMaxOutputTokens(), props.getChatThinkingLevel());

        GeminiPayloads.Parsed parsed = GeminiPayloads.parse(post(body));
        if (parsed.message() == null) {
            log.info("Gemini returned no content (finishReason={}, blockReason={})",
                    parsed.finishReason(), parsed.blockReason());
        }
        return new LlmReply(
                parsed.message() == null ? null : write(parsed.message()),
                parsed.text(), parsed.toolCalls(), parsed.finishReason(), parsed.blockReason());
    }

    private Map<String, Object> post(Map<String, Object> body) {
        for (int attempt = 1; ; attempt++) {
            try {
                Map<String, Object> response = http.post()
                        .uri("/models/{model}:generateContent", props.getChatModel())
                        .header("x-goog-api-key", props.getApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(RESPONSE_TYPE);
                return response == null ? Map.of() : response;
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                if ((status == 429 || status >= 500) && attempt < MAX_ATTEMPTS) {
                    pause(1500L * attempt);
                    continue;
                }
                // Google's error text (wrong model name, bad tool schema...) is what you need when debugging.
                log.warn("Gemini chat request failed: HTTP {} {}", status, clip(e.getResponseBodyAsString(), 500));
                throw new AiUnavailableException("Chat request failed with HTTP " + status);
            } catch (ResourceAccessException e) {
                // A timeout means the model was already working; asking again would only repeat the wait.
                if (!isTimeout(e) && attempt < MAX_ATTEMPTS) {
                    pause(1000L * attempt);
                    continue;
                }
                log.warn("Gemini chat connection problem: {}", rootMessage(e));
                throw new AiUnavailableException(isTimeout(e)
                        ? "The assistant took too long to respond" : "Could not reach the chat service");
            } catch (RestClientException e) {
                // For example the body could not be read: "Error while extracting response ... Read timed out".
                log.warn("Gemini chat response problem: {}", rootMessage(e));
                throw new AiUnavailableException(isTimeout(e)
                        ? "The assistant took too long to respond"
                        : "The chat service sent a response that could not be read");
            }
        }
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable t = error; t != null; t = (t.getCause() == t ? null : t.getCause())) {
            if (t instanceof java.net.SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    private Map<String, Object> read(String json) {
        try {
            return mapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored chat message is not valid JSON", e);
        }
    }

    private String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise chat message", e);
        }
    }

    private static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("Interrupted while waiting to retry");
        }
    }
}
