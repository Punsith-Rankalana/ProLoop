package com.jobplatform.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * Calls Google's embedContent REST endpoint:
 *   POST {baseUrl}/models/{model}:embedContent   with header x-goog-api-key
 *
 * The key is only ever sent in that header and is never logged.
 */
@Service
public class GeminiEmbeddingService implements EmbeddingService {

    private static final int MAX_ATTEMPTS = 3;

    private final AiProperties props;
    private final RestClient http;

    public GeminiEmbeddingService(AiProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(1, props.getTimeoutSeconds()) * 1000;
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
    public String modelName() {
        return props.getEmbeddingModel();
    }

    @Override
    public int dimensions() {
        return props.getEmbeddingDimensions();
    }

    @Override
    public double[] embed(String text) {
        if (!isEnabled()) {
            throw new AiUnavailableException("GEMINI_API_KEY is not configured");
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Text to embed must not be blank");
        }

        Map<String, Object> body = Map.of(
                "model", "models/" + props.getEmbeddingModel(),
                "content", Map.of("parts", List.of(Map.of("text", text))),
                "outputDimensionality", props.getEmbeddingDimensions());

        for (int attempt = 1; ; attempt++) {
            try {
                EmbedResponse response = http.post()
                        .uri("/models/{model}:embedContent", props.getEmbeddingModel())
                        .header("x-goog-api-key", props.getApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(EmbedResponse.class);
                return toVector(response);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                if (retryable && attempt < MAX_ATTEMPTS) {
                    pause(1000L * attempt);
                    continue;
                }
                throw new AiUnavailableException("Embedding request failed with HTTP " + status);
            } catch (ResourceAccessException e) {
                if (attempt < MAX_ATTEMPTS) {
                    pause(500L * attempt);
                    continue;
                }
                throw new AiUnavailableException("Could not reach the embedding service");
            }
        }
    }

    private double[] toVector(EmbedResponse response) {
        if (response == null || response.embedding() == null
                || response.embedding().values() == null || response.embedding().values().isEmpty()) {
            throw new AiUnavailableException("Embedding response was empty");
        }
        List<Double> values = response.embedding().values();
        double[] raw = new double[values.size()];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = values.get(i);
        }
        return VectorMath.truncateAndNormalize(raw, props.getEmbeddingDimensions());
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("Interrupted while waiting to retry");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EmbedResponse(Embedding embedding) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Embedding(List<Double> values) {
    }
}
