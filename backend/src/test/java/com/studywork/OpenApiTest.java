package com.studywork;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 23 — Swagger/OpenAPI verification: the docs endpoint documents every
 * API group with the JWT bearer scheme, and the interactive UI loads.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void openApiJsonDocumentsEndpointsAndBearerScheme() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("StudyWork API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme")
                        .value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat")
                        .value("JWT"))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> paths = JsonPath.read(body, "$.paths");
        // every controller group is documented
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/auth"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/admin"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/classrooms"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/assignments"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/submissions"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/feedback"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/study-tasks"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/dashboard"));
        assertThat(paths.keySet()).anyMatch(p -> p.startsWith("/api/v1/ai"));
        // Documented path items covering the controller operations.
        assertThat(paths.size()).isGreaterThanOrEqualTo(30);

        // summaries/descriptions present (sampled across controllers)
        assertThat(JsonPath.<String>read(body,
                "$.paths['/api/v1/study-tasks'].post.summary")).isNotBlank();
        assertThat(JsonPath.<String>read(body,
                "$.paths['/api/v1/study-tasks'].post.description")).isNotBlank();
        assertThat(JsonPath.<String>read(body,
                "$.paths['/api/v1/dashboard/student'].get.summary")).isNotBlank();
        assertThat(JsonPath.<String>read(body,
                "$.paths['/api/v1/ai/assignments/{id}/explain'].post.summary"))
                .isNotBlank();
        // example request body visible for a POST operation
        assertThat(JsonPath.<Object>read(body,
                "$.paths['/api/v1/study-tasks'].post.requestBody"))
                .isNotNull();
    }

    @Test
    void swaggerUiLoads() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
        // /swagger-ui.html either serves the UI or redirects to it
        MvcResult redirect = mockMvc.perform(get("/swagger-ui.html")).andReturn();
        assertThat(redirect.getResponse().getStatus())
                .isBetween(200, 399);
    }

    @Test
    void apiDocsArePublicButProtectedEndpointsStill401() throws Exception {
        // docs reachable without a token
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
        // ...while real endpoints still enforce auth
        mockMvc.perform(get("/api/v1/study-tasks"))
                .andExpect(status().isUnauthorized());
    }
}
