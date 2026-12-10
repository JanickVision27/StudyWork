package com.studywork;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 9 — auth API end-to-end tests: register / login / me / profile with
 * the full error contract (409 duplicate, 401 bad credentials and missing
 * token, 400 validation and invitation code).
 *
 * <p>Runs on H2 (test profile) with the real security filter chain, so the
 * JWT filter, entry point and BCrypt encoding are all exercised.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiTest {

    /** Test-profile invitation code (application-test.properties). */
    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@studywork.test";
    }

    private String registerStudent(String email, String password) throws Exception {
        String body = """
                {"name":"Test Student","email":"%s","password":"%s","role":"STUDENT"}
                """.formatted(email, password);
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"))
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.parse(response).read("$.data.token");
    }

    // ---------- register ----------

    @Test
    void registerStudentReturnsTokenAndUser() throws Exception {
        String email = uniqueEmail();
        registerStudent(email, "password123");
    }

    @Test
    void registerDuplicateEmailReturns409() throws Exception {
        String email = uniqueEmail();
        registerStudent(email, "password123");

        String body = """
                {"name":"Dup","email":"%s","password":"password123","role":"STUDENT"}
                """.formatted(email);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void registerTeacherWithoutInvitationCodeReturns400() throws Exception {
        String body = """
                {"name":"T","email":"%s","password":"password123","role":"TEACHER"}
                """.formatted(uniqueEmail());
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void registerTeacherWithInvitationCodeSucceeds() throws Exception {
        String email = uniqueEmail();
        String body = """
                {"name":"Teacher","email":"%s","password":"password123","role":"TEACHER",
                 "invitationCode":"%s"}
                """.formatted(email, TEACHER_CODE);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.role").value("TEACHER"));
    }

    @Test
    void registerInvalidRoleReturns400() throws Exception {
        String body = """
                {"name":"X","email":"%s","password":"password123","role":"ROBOT"}
                """.formatted(uniqueEmail());
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void registerWeakPasswordReturns400() throws Exception {
        String body = """
                {"name":"X","email":"%s","password":"short","role":"STUDENT"}
                """.formatted(uniqueEmail());
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ---------- login ----------

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        String email = uniqueEmail();
        registerStudent(email, "password123");

        String body = """
                {"email":"%s","password":"wrong-password"}
                """.formatted(email);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void loginSuccessReturnsToken() throws Exception {
        String email = uniqueEmail();
        registerStudent(email, "password123");

        String body = """
                {"email":"%s","password":"password123"}
                """.formatted(email);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value(email));
    }

    // ---------- me ----------

    @Test
    void meWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void meWithTokenReturnsCurrentUser() throws Exception {
        String email = uniqueEmail();
        String token = registerStudent(email, "password123");

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    // ---------- profile ----------

    @Test
    void updateProfileChangesName() throws Exception {
        String email = uniqueEmail();
        String token = registerStudent(email, "password123");

        mockMvc.perform(put("/api/v1/auth/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Renamed Student\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed Student"))
                .andExpect(jsonPath("$.data.email").value(email));
    }

    @Test
    void protectedEndpointWithGarbageTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }
}
