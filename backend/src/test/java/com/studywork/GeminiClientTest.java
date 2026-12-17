package com.studywork;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studywork.ai.GeminiClient;
import com.studywork.config.GeminiConfig;
import com.studywork.exception.AiServiceException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * STEP 16 — GeminiClient gate tests against a local mock HTTP server
 * (JDK {@link HttpServer}; no real network): candidate-text extraction,
 * 403/429/timeout/network/malformed handling, header/payload shape, and
 * graceful degradation when the API key is missing.
 */
class GeminiClientTest {

    private HttpServer server;
    private int port;
    private final AtomicInteger requestCount = new AtomicInteger();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastApiKey = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    private volatile int responseStatus = 200;
    private volatile String responseBody = "";
    private volatile long delayMs = 0;

    @BeforeEach
    void startMockServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            requestCount.incrementAndGet();
            lastPath.set(exchange.getRequestURI().getPath());
            lastApiKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            lastBody.set(new String(
                    exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (delayMs > 0) {
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] payload = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, payload.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(payload);
            }
        });
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    void stopMockServer() {
        if (server != null) {
            server.stop(0);
        }
        delayMs = 0;
    }

    private GeminiClient client(long readTimeoutMs) {
        GeminiConfig config = new GeminiConfig();
        config.setApiKey("test-api-key");
        config.setModel("gemini-2.0-flash");
        config.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        config.setConnectTimeoutMs(1000);
        config.setReadTimeoutMs(readTimeoutMs);
        return new GeminiClient(config, new ObjectMapper());
    }

    private static String envelope(String innerText) {
        try {
            java.util.Map<String, Object> part = new java.util.LinkedHashMap<>();
            part.put("text", innerText);
            java.util.Map<String, Object> content =
                    java.util.Map.of("parts", java.util.List.of(part));
            java.util.Map<String, Object> candidate = new java.util.LinkedHashMap<>();
            candidate.put("content", content);
            candidate.put("finishReason", "STOP");
            java.util.Map<String, Object> root =
                    java.util.Map.of("candidates", java.util.List.of(candidate));
            return new ObjectMapper().writeValueAsString(root);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---------- success path ----------

    @Test
    void extractsCandidateTextAndSendsApiKeyHeaderAndJsonMode() {
        responseBody = envelope("{\"ok\":true}");

        String text = client(5000).generateContent(
                "system rules", "user prompt", true);

        assertThat(text).isEqualTo("{\"ok\":true}");
        assertThat(requestCount.get()).isEqualTo(1);
        assertThat(lastPath.get())
                .isEqualTo("/v1beta/models/gemini-2.0-flash:generateContent");
        assertThat(lastApiKey.get()).isEqualTo("test-api-key");
        // native format payload: system instruction + json mime type
        assertThat(lastBody.get()).contains("system rules").contains("user prompt")
                .contains("\"systemInstruction\"")
                .contains("\"responseMimeType\":\"application/json\"");
    }

    @Test
    void withoutJsonModeNoResponseMimeTypeIsSent() {
        responseBody = envelope("plain text");
        client(5000).generateContent(null, "hello", false);
        assertThat(lastBody.get()).doesNotContain("responseMimeType");
    }

    // ---------- error mapping ----------

    @Test
    void upstream403InvalidKeyBecomes502() {
        responseStatus = 403;
        responseBody = "{\"error\":{\"message\":\"API key not valid\"}}";
        assertThatThrownBy(() -> client(5000).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.BAD_GATEWAY))
                .hasMessageContaining("403")
                // never leaks the key
                .satisfies(ex -> assertThat(ex.getMessage())
                        .doesNotContain("test-api-key"));
    }

    @Test
    void upstream503PreservesTemporaryUnavailability() {
        responseStatus = 503;
        responseBody = "busy";
        assertThatThrownBy(() -> client(5000).generateContent("s", "u", true))
                .isInstanceOfSatisfying(AiServiceException.class, failure ->
                        assertThat(failure.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE))
                .hasMessageContaining("temporarily unavailable");
    }

    @Test
    void upstream429RateLimitBecomes429() {
        responseStatus = 429;
        responseBody = "{\"error\":{\"message\":\"quota\"}}";
        assertThatThrownBy(() -> client(5000).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.TOO_MANY_REQUESTS))
                .hasMessageContaining("rate limit");
    }

    @Test
    void readTimeoutBecomes504() {
        delayMs = 1500;
        responseBody = envelope("never arrives");
        assertThatThrownBy(() -> client(300).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    }

    @Test
    void networkFailureBecomes502() {
        // server stopped → connection refused
        server.stop(0);
        assertThatThrownBy(() -> client(1000).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.BAD_GATEWAY))
                .hasMessageContaining("unreachable");
    }

    @Test
    void malformedResponseBodyBecomes502() {
        responseBody = "<html>oops</html>";
        assertThatThrownBy(() -> client(5000).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.BAD_GATEWAY))
                .hasMessageContaining("malformed");
    }

    @Test
    void missingCandidatesBecomes502() {
        responseBody = "{}";
        assertThatThrownBy(() -> client(5000).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void blockedPromptBecomes422() {
        responseBody = "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"},\"candidates\":[]}";
        assertThatThrownBy(() -> client(5000).generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY))
                .hasMessageContaining("SAFETY");
    }

    // ---------- graceful degradation ----------

    @Test
    void missingApiKeyFailsFastWith503AndNeverCallsTheNetwork() {
        GeminiConfig config = new GeminiConfig();
        config.setApiKey(""); // GEMINI_API_KEY not configured
        config.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        GeminiClient client = new GeminiClient(config, new ObjectMapper());

        assertThatThrownBy(() -> client.generateContent("s", "u", true))
                .isInstanceOf(AiServiceException.class)
                .satisfies(ex -> assertThat(
                        ((AiServiceException) ex).getStatus())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE))
                .hasMessageContaining("disabled");
        assertThat(requestCount.get()).isZero();
        assertThat(config.isEnabled()).isFalse();
    }

    @Test
    void configDefaultsMatchSpec() {
        GeminiConfig config = new GeminiConfig();
        assertThat(config.getConnectTimeoutMs()).isEqualTo(10_000);
        assertThat(config.getReadTimeoutMs()).isEqualTo(30_000);
        assertThat(config.getModel()).isEqualTo("gemini-1.5-flash");
        assertThat(config.generateContentUrl())
                .endsWith("/gemini-1.5-flash:generateContent");
    }
}
