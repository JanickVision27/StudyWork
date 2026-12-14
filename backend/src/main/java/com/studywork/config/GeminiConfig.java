package com.studywork.config;

import com.studywork.ai.AiKeyValidator;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Gemini AI integration settings.
 *
 * <p>Bound from the {@code app.gemini.*} properties, which are fed by the
 * {@code GEMINI_API_KEY} and {@code GEMINI_MODEL} environment variables
 * (see application.properties / .env.example).</p>
 *
 * <p>Placeholder for now — the HTTP client that calls the Gemini API is implemented
 * in a later step; this class only carries the configuration.</p>
 */
@Component
@ConfigurationProperties(prefix = "app.gemini")
public class GeminiConfig {

    /** Google AI Studio API key ({@code GEMINI_API_KEY}). */
    private String apiKey;

    /** Model id, e.g. {@code gemini-1.5-flash} ({@code GEMINI_MODEL}). */
    private String model = "gemini-1.5-flash";

    /** Base URL of the Gemini generateContent endpoint (overridable for tests). */
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta/models";

    /** Connection timeout in ms (spec: 10s). */
    private long connectTimeoutMs = 10_000;

    /** Read timeout in ms (spec: 30s). */
    private long readTimeoutMs = 30_000;

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * AI is enabled only when a non-blank API key is configured. A missing key
     * degrades gracefully: this returns {@code false}, AI endpoints answer 503
     * and the core application keeps working (spec requirement).
     */
    public boolean isEnabled() {
        return AiKeyValidator.isConfigured(apiKey);
    }

    public long getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(long connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public long getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(long readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    /** Full URL of the {@code generateContent} method for the configured model. */
    public String generateContentUrl() {
        return baseUrl + "/" + model + ":generateContent";
    }
}
