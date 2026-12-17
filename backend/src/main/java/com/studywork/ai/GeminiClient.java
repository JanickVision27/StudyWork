package com.studywork.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studywork.config.GeminiConfig;
import com.studywork.exception.AiServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Iterator;
import java.util.Map;

/**
 * HTTP client for the Gemini API (STEP 16).
 *
 * <p><b>API format (documented):</b> the <b>native Gemini REST format</b>
 * (v1beta {@code models/{model}:generateContent}) with an
 * {@code x-goog-api-key} header — NOT the OpenAI-compatible endpoint. The
 * request body is {@code {contents:[{role:"user",parts:[{text}]}],
 * systemInstruction:{parts:[{text}]}, generationConfig:{responseMimeType}}};
 * supported models include {@code gemini-2.5-flash},
 * {@code gemini-2.0-flash} and {@code gemini-1.5-flash}
 * ({@code GEMINI_MODEL}).</p>
 *
 * <p><b>Timeouts (configurable):</b> connection 10s / read 30s by default
 * ({@code app.gemini.connect-timeout-ms / read-timeout-ms}).</p>
 *
 * <p><b>Error handling:</b> upstream 403 → 502 configuration error, 429 →
 * 429 rate limit, read timeout / upstream 504 → 504, network failure → 502,
 * HTTP-OK-but-unparseable payload → 502. All via
 * {@link AiServiceException} (enveloped by GlobalExceptionHandler).</p>
 *
 * <p><b>Logging policy:</b> only status codes, model and payload sizes are
 * logged — never the API key and never full prompts/completions (they may
 * contain student data).</p>
 *
 * <p><b>Graceful degradation:</b> without an API key
 * {@link GeminiConfig#isEnabled()} is false and every call fails fast with
 * a 503 {@link AiServiceException}; the rest of the application is
 * unaffected.</p>
 */
@Component
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private final GeminiConfig config;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final GroqService groqService;

    public GeminiClient(GeminiConfig config, ObjectMapper objectMapper) {
        this(config, objectMapper, null);
    }

    @Autowired
    public GeminiClient(GeminiConfig config, ObjectMapper objectMapper,
                        GroqService groqService) {
        this.config = config;
        this.objectMapper = objectMapper;
        this.groqService = groqService;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) config.getConnectTimeoutMs());
        requestFactory.setReadTimeout((int) config.getReadTimeoutMs());
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Sends one chat-completion request and returns the concatenated text of
     * the first candidate.
     *
     * @param systemInstruction safety/system prompt (may be null)
     * @param userText          user prompt (minimal necessary context only)
     * @param jsonMode          ask the model for {@code application/json}
     */
    public String generateContent(String systemInstruction, String userText,
                                  boolean jsonMode) {
        if (!config.isEnabled()) {
            if (groqService != null && groqService.isEnabled()) {
                log.info("Gemini is not configured; routing AI request to Groq");
                return groqService.generateContent(fallbackPrompt(
                        systemInstruction, userText, jsonMode));
            }
            throw new AiServiceException(
                    "AI features are disabled (GEMINI_API_KEY is not configured)",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        try {
            return generateWithGemini(systemInstruction, userText, jsonMode);
        } catch (RuntimeException ex) {
            if (groqService == null || !groqService.isEnabled()) {
                throw ex;
            }
            log.warn("Gemini request failed; failing over to Groq: model={}, cause={}",
                    config.getModel(), ex.getClass().getSimpleName());
            try {
                return groqService.generateContent(fallbackPrompt(
                        systemInstruction, userText, jsonMode));
            } catch (RuntimeException groqFailure) {
                log.warn("Groq fallback failed; retrying Gemini: model={}, cause={}",
                        config.getModel(), groqFailure.getClass().getSimpleName());
                try {
                    return generateWithGemini(systemInstruction, userText, jsonMode);
                } catch (RuntimeException retryFailure) {
                    retryFailure.addSuppressed(ex);
                    retryFailure.addSuppressed(groqFailure);
                    throw retryFailure;
                }
            }
        }
    }

    private String generateWithGemini(String systemInstruction, String userText,
                                      boolean jsonMode) {
        if (!config.isEnabled()) {
            throw new AiServiceException(
                    "AI features are disabled (GEMINI_API_KEY is not configured)",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        ObjectNode payload = objectMapper.createObjectNode();
        payload.putArray("contents")
                .addObject()
                .put("role", "user")
                .putArray("parts")
                .addObject()
                .put("text", userText);
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            payload.putObject("systemInstruction")
                    .putArray("parts")
                    .addObject()
                    .put("text", systemInstruction);
        }
        if (jsonMode) {
            payload.putObject("generationConfig")
                    .put("responseMimeType", "application/json");
        }

        // Log metadata only — never the key, never the prompt/completion text.
        log.info("Gemini request: model={}, jsonMode={}, userPromptChars={}",
                config.getModel(), jsonMode, userText.length());

        String raw;
        try {
            raw = restClient.post()
                    .uri(config.generateContentUrl())
                    .header("x-goog-api-key", config.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toEntity(String.class)
                    .getBody();
        } catch (RestClientResponseException ex) {
            throw mapUpstreamStatus(ex.getStatusCode().value());
        } catch (ResourceAccessException ex) {
            throw mapNetworkFailure(ex);
        } catch (RestClientException ex) {
            // Read timeouts while streaming the body arrive here instead of
            // as ResourceAccessException.
            if (hasTimeoutCause(ex)) {
                throw new AiServiceException("AI request timed out",
                        HttpStatus.GATEWAY_TIMEOUT, ex);
            }
            if (hasIoCause(ex)) {
                throw new AiServiceException("AI service is unreachable (network error)",
                        HttpStatus.BAD_GATEWAY, ex);
            }
            throw new AiServiceException("AI service call failed",
                    HttpStatus.BAD_GATEWAY, ex);
        }

        String text = extractText(raw);
        log.info("Gemini response: chars={}", text.length());
        return text;
    }

    private String fallbackPrompt(String systemInstruction, String userText,
                                  boolean jsonMode) {
        StringBuilder prompt = new StringBuilder();
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            prompt.append(systemInstruction.strip()).append("\n\n");
        }
        prompt.append(userText);
        if (jsonMode) {
            prompt.append("\n\nReturn valid JSON only, without markdown code fences or commentary.");
        }
        return prompt.toString();
    }

    /** Maps upstream HTTP status codes to enveloped API errors. */
    private AiServiceException mapUpstreamStatus(int status) {
        return switch (status) {
            case 403 -> new AiServiceException(
                    "AI service rejected the API key (upstream 403)",
                    HttpStatus.BAD_GATEWAY);
            case 429 -> new AiServiceException(
                    "AI rate limit exceeded, please retry later (upstream 429)",
                    HttpStatus.TOO_MANY_REQUESTS);
            case 503 -> new AiServiceException(
                    "The AI provider is temporarily unavailable. Please try again shortly.",
                    HttpStatus.SERVICE_UNAVAILABLE);
            case 504, 408 -> new AiServiceException(
                    "AI request timed out (upstream " + status + ")",
                    HttpStatus.GATEWAY_TIMEOUT);
            default -> new AiServiceException(
                    "AI service returned HTTP " + status,
                    HttpStatus.BAD_GATEWAY);
        };
    }

    private boolean hasTimeoutCause(Throwable ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof SocketTimeoutException) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null && message.toLowerCase().contains("timed out")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private boolean hasIoCause(Throwable ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof IOException) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private AiServiceException mapNetworkFailure(ResourceAccessException ex) {
        Throwable cause = ex.getCause();
        if (cause instanceof SocketTimeoutException
                || (cause != null && cause.getMessage() != null
                        && cause.getMessage().toLowerCase().contains("timed out"))) {
            return new AiServiceException("AI request timed out",
                    HttpStatus.GATEWAY_TIMEOUT, ex);
        }
        if (cause instanceof IOException) {
            return new AiServiceException("AI service is unreachable (network error)",
                    HttpStatus.BAD_GATEWAY, ex);
        }
        return new AiServiceException("AI service call failed",
                HttpStatus.BAD_GATEWAY, ex);
    }

    /**
     * Extracts {@code candidates[0].content.parts[*].text} from the native
     * Gemini response. A payload without usable text (empty candidates,
     * blocked prompt, HTML error page…) is a malformed upstream response.
     */
    private String extractText(String raw) {
        JsonNode root;
        try {
            root = objectMapper.readTree(raw);
        } catch (Exception ex) {
            throw new AiServiceException("AI returned a malformed response",
                    HttpStatus.BAD_GATEWAY, ex);
        }
        JsonNode candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            String blockReason = root.path("promptFeedback").path("blockReason").asText("");
            if (!blockReason.isEmpty() && !"null".equals(blockReason)) {
                throw new AiServiceException("AI response was blocked (" + blockReason + ")",
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            throw new AiServiceException("AI returned a malformed response (no candidates)",
                    HttpStatus.BAD_GATEWAY);
        }
        StringBuilder text = new StringBuilder();
        Iterator<JsonNode> parts = candidates.get(0).path("content").path("parts").iterator();
        while (parts.hasNext()) {
            JsonNode part = parts.next();
            if (part.hasNonNull("text")) {
                text.append(part.get("text").asText());
            }
        }
        if (text.isEmpty()) {
            throw new AiServiceException("AI returned an empty response",
                    HttpStatus.BAD_GATEWAY);
        }
        return text.toString();
    }

    /** Exposed for tests: the configured model id (never the key). */
    public String getModel() {
        return config.getModel();
    }

    /** Exposed for tests. */
    public Map<String, Object> describe() {
        return Map.of("model", config.getModel(), "enabled", config.isEnabled());
    }
}
