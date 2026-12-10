package com.studywork;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 16 completion gate — graceful degradation: with an empty
 * {@code GEMINI_API_KEY} the application must still start and serve the
 * core API, while AI endpoints answer 503 (AI disabled) instead of failing
 * at startup or hanging.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.gemini.api-key=")
class AiDegradationTest {

    @Autowired
    private MockMvc mockMvc;

    private String registerStudent() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@studywork.test";
        String body = """
                {"name":"No Key","email":"%s","password":"password123","role":"STUDENT"}
                """.formatted(email);
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.token", String.class);
    }

    @Test
    void coreApiStillWorksWithoutGeminiKey() throws Exception {
        // registration (the setup above) already proved 201; login works too
        String email = "login-" + UUID.randomUUID() + "@studywork.test";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"L\",\"email\":\"" + email
                                + "\",\"password\":\"password123\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email
                                + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        // non-AI features keep working: study tasks
        String token = registerStudent();
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"still works\",\"estimatedHours\":1}"))
                .andExpect(status().isCreated());
    }

    @Test
    void aiEndpointReturns503WhenKeyMissing() throws Exception {
        String token = registerStudent();

        // create one pending task so plan generation reaches the AI call
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"needs ai\",\"estimatedHours\":1}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + LocalDate.now().plusDays(1)
                                + "\",\"endDate\":\"" + LocalDate.now().plusDays(3)
                                + "\",\"availableHoursPerDay\":2}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("disabled")));
    }
}
