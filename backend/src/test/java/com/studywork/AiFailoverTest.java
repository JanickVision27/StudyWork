package com.studywork;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studywork.ai.GeminiClient;
import com.studywork.ai.AiKeyValidator;
import com.studywork.ai.GroqService;
import com.studywork.config.GeminiConfig;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AiFailoverTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<String> paths = new ArrayList<>();
    private final List<String> groqModels = new CopyOnWriteArrayList<>();
    private final AtomicReference<String> groqAuthorization = new AtomicReference<>();
    private final AtomicReference<String> groqBody = new AtomicReference<>();
    private volatile boolean failPrimaryGroqModel;
    private volatile boolean failAllGroqModels;
    private volatile boolean recoverGeminiOnRetry;
    private int geminiAttempts;
    private HttpServer server;
    private int port;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            paths.add(path);
            int status;
            String body;
            if (path.equals("/chat/completions")) {
                groqAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                groqBody.set(new String(exchange.getRequestBody().readAllBytes(),
                        StandardCharsets.UTF_8));
                try {
                    String requestedModel = objectMapper.readTree(groqBody.get())
                            .path("model").asText();
                    groqModels.add(requestedModel);
                    if (failAllGroqModels || (failPrimaryGroqModel
                            && requestedModel.equals("openai/gpt-oss-120b"))) {
                        status = requestedModel.equals("openai/gpt-oss-120b") ? 400 : 404;
                    } else {
                        status = 200;
                    }
                } catch (Exception ex) {
                    throw new IOException("Invalid test request", ex);
                }
                body = status == 200
                        ? "{\"choices\":[{\"message\":{\"content\":\"```json\\n{\\\"ok\\\":true}\\n```\"}}]}"
                        : "{}";
            } else {
                exchange.getRequestBody().readAllBytes();
                geminiAttempts++;
                status = recoverGeminiOnRetry && geminiAttempts > 1 ? 200 : 503;
                body = status == 200
                        ? "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"ok\\\":true}\"}]}}]}"
                        : "{}";
            }

            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void fallsBackToGroqAndStripsJsonCodeFence() throws Exception {
        GeminiConfig geminiConfig = new GeminiConfig();
        geminiConfig.setApiKey("gemini-test-key");
        geminiConfig.setModel("gemini-2.0-flash");
        geminiConfig.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        GroqService groq = new GroqService("groq-test-key", "openai/gpt-oss-120b",
                "http://localhost:" + port, "openai/gpt-oss-20b", objectMapper);
        GeminiClient client = new GeminiClient(geminiConfig, objectMapper, groq);

        String result = client.generateContent("Return JSON only", "user prompt", true);

        assertThat(result).isEqualTo("{\"ok\":true}");
        assertThat(paths).containsExactly(
                "/v1beta/models/gemini-2.0-flash:generateContent",
                "/chat/completions");
        assertThat(groqAuthorization.get()).isEqualTo("Bearer groq-test-key");

        JsonNode request = objectMapper.readTree(groqBody.get());
        assertThat(request.path("model").asText()).isEqualTo("openai/gpt-oss-120b");
        assertThat(request.path("messages").get(0).path("content").asText())
                .contains("Return JSON only", "user prompt");
        assertThat(request.has("tools")).isFalse();
        assertThat(request.has("tool_choice")).isFalse();
        assertThat(request.has("reasoning_effort")).isFalse();
        assertThat(request.has("response_format")).isFalse();
    }

    @Test
    void routesDirectlyToGroqWhenGeminiIsNotConfigured() {
        GeminiConfig geminiConfig = new GeminiConfig();
        geminiConfig.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        GroqService groq = new GroqService("groq-test-key", "openai/gpt-oss-120b",
                "http://localhost:" + port, "openai/gpt-oss-20b", objectMapper);
        GeminiClient client = new GeminiClient(geminiConfig, objectMapper, groq);

        String result = client.generateContent(null, "direct prompt", false);

        assertThat(result).isEqualTo("{\"ok\":true}");
        assertThat(paths).containsExactly("/chat/completions");
    }

    @Test
    void retriesGroqWithAlternateWhenConfiguredModelFails() {
        failPrimaryGroqModel = true;
        GeminiConfig geminiConfig = new GeminiConfig();
        geminiConfig.setApiKey("gemini-test-key");
        geminiConfig.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        GroqService groq = new GroqService("groq-test-key", "openai/gpt-oss-120b",
                "http://localhost:" + port, "openai/gpt-oss-20b", objectMapper);
        GeminiClient client = new GeminiClient(geminiConfig, objectMapper, groq);

        String result = client.generateContent(null, "prompt", false);

        assertThat(result).isEqualTo("{\"ok\":true}");
        assertThat(groqModels).containsExactly(
                "openai/gpt-oss-120b", "openai/gpt-oss-20b");
    }

    @Test
    void retriesGeminiIfBothGroqModelsFail() {
        failPrimaryGroqModel = true;
        failAllGroqModels = true;
        recoverGeminiOnRetry = true;
        GeminiConfig geminiConfig = new GeminiConfig();
        geminiConfig.setApiKey("gemini-test-key");
        geminiConfig.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        GroqService groq = new GroqService("groq-test-key", "openai/gpt-oss-120b",
                "http://localhost:" + port, "openai/gpt-oss-20b", objectMapper);
        GeminiClient client = new GeminiClient(geminiConfig, objectMapper, groq);

        String result = client.generateContent(null, "prompt", false);

        assertThat(result).isEqualTo("{\"ok\":true}");
        assertThat(paths).containsExactly(
                "/v1beta/models/gemini-1.5-flash:generateContent",
                "/chat/completions",
                "/chat/completions",
                "/v1beta/models/gemini-1.5-flash:generateContent");
    }

    @Test
    void recoversAfter503AndTwoGroqFailuresWithoutRecreatingClients() {
        failAllGroqModels = true;
        var config = new GeminiConfig();
        config.setApiKey("gemini-test-key");
        config.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        var groq = new GroqService("groq-test-key", "openai/gpt-oss-120b",
                "http://localhost:" + port, "alternate-model", objectMapper);
        var client = new GeminiClient(config, objectMapper, groq);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> client.generateContent(null, "prompt", true))
                .isInstanceOf(com.studywork.exception.AiServiceException.class);
        assertThat(groqModels).containsExactly("openai/gpt-oss-120b", "alternate-model");
        failAllGroqModels = false;
        assertThat(client.generateContent(null, "prompt", true)).isEqualTo("{\"ok\":true}");
    }

    @Test
    void skipsPlaceholderProviderKeys() {
        assertThat(AiKeyValidator.isConfigured(null)).isFalse();
        assertThat(AiKeyValidator.isConfigured("  ")).isFalse();
        assertThat(AiKeyValidator.isConfigured("your_groq_api_key_here")).isFalse();
        assertThat(AiKeyValidator.isConfigured("PLACEHOLDER")).isFalse();
        assertThat(AiKeyValidator.isConfigured("short")).isFalse();
        assertThat(AiKeyValidator.isConfigured("gsk_valid_api_key_123")).isTrue();
    }

    @Test
    void doesNotCallGroqWhenItsKeyIsAPlaceholder() {
        GeminiConfig geminiConfig = new GeminiConfig();
        geminiConfig.setApiKey("gemini-test-key");
        geminiConfig.setBaseUrl("http://localhost:" + port + "/v1beta/models");
        GroqService groq = new GroqService("your_groq_api_key_here",
                "openai/gpt-oss-120b", "http://localhost:" + port, "openai/gpt-oss-20b", objectMapper);
        GeminiClient client = new GeminiClient(geminiConfig, objectMapper, groq);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> client.generateContent(null, "prompt", false))
                .isInstanceOf(com.studywork.exception.AiServiceException.class);

        assertThat(paths).containsExactly(
                "/v1beta/models/gemini-1.5-flash:generateContent");
    }
}
