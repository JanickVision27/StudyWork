package com.studywork.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.studywork.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** HTTP client for Groq's OpenAI-compatible chat-completions API. */
@Component
public class GroqService {

    private static final Logger log = LoggerFactory.getLogger(GroqService.class);
    private final String fallbackModel;
    private static final Pattern CODE_FENCE = Pattern.compile(
            "(?is)^\\s*```(?:json)?\\s*(.*?)\\s*```\\s*$");

    private final String apiKey;
    private final String model;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public GroqService(@Value("${groq.api.key:}") String apiKey,
                       @Value("${groq.model:openai/gpt-oss-120b}") String model,
                       @Value("${groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
                       @Value("${groq.fallback-model:openai/gpt-oss-20b}") String fallbackModel,
                       ObjectMapper objectMapper) {
        this.apiKey = apiKey;
        this.model = model;
        this.fallbackModel = fallbackModel.trim();
        this.objectMapper = objectMapper;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(30_000);
        this.restClient = RestClient.builder().requestFactory(factory).baseUrl(baseUrl).build();
    }

    public boolean isEnabled() {
        return AiKeyValidator.isConfigured(apiKey);
    }

    public String generateContent(String prompt) {
        if (!isEnabled()) {
            throw new AiServiceException("Groq AI fallback is not configured",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        try {
            return generateWithModel(prompt, model);
        } catch (AiServiceException primaryFailure) {
            if (fallbackModel.isEmpty() || fallbackModel.equalsIgnoreCase(model)) {
                throw primaryFailure;
            }
            log.warn("Groq model failed; trying fallback model: primary={}, fallback={}, cause={}",
                    model, fallbackModel, primaryFailure.getClass().getSimpleName());
            try {
                return generateWithModel(prompt, fallbackModel);
            } catch (AiServiceException fallbackFailure) {
                fallbackFailure.addSuppressed(primaryFailure);
                throw fallbackFailure;
            }
        }
    }

    private String generateWithModel(String prompt, String requestedModel) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("model", requestedModel);
        payload.putArray("messages")
                .addObject()
                .put("role", "user")
                .put("content", prompt);
        // Both models must support this payload. Planner JSON needs no browser or model-specific tools.

        log.info("Groq request: model={}, promptChars={}", requestedModel, prompt.length());

        String raw;
        try {
            raw = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            log.warn("Groq returned HTTP {}", ex.getStatusCode().value());
            throw new AiServiceException("Groq AI service call failed",
                    HttpStatus.BAD_GATEWAY, ex);
        } catch (RestClientException ex) {
            log.warn("Groq AI service call failed ({})", ex.getClass().getSimpleName());
            throw new AiServiceException("Groq AI service call failed",
                    HttpStatus.BAD_GATEWAY, ex);
        }

        try {
            JsonNode content = objectMapper.readTree(raw)
                    .path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new AiServiceException("Groq returned an empty response",
                        HttpStatus.BAD_GATEWAY);
            }
            String text = stripCodeFence(content.asText());
            log.info("Groq response: model={}, chars={}", requestedModel, text.length());
            return text;
        } catch (AiServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiServiceException("Groq returned a malformed response",
                    HttpStatus.BAD_GATEWAY, ex);
        }
    }

    private String stripCodeFence(String text) {
        Matcher matcher = CODE_FENCE.matcher(text);
        return matcher.matches() ? matcher.group(1).strip() : text.strip();
    }
}
