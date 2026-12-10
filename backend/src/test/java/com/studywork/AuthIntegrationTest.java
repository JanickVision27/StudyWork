package com.studywork;

import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 22 — authentication integration: register → login → JWT-protected
 * access, plus missing / invalid / expired token handling (401).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    private static final String JWT_SECRET =
            "test-secret-key-for-unit-tests-0123456789abcdef";

    @Autowired
    private MockMvc mockMvc;

    private String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@studywork.test";
    }

    @Test
    void registerThenLoginThenAccessProtectedEndpointWithJwt() throws Exception {
        String email = uniqueEmail();

        // 1. register → 201 with token
        String reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Auth User\",\"email\":\"" + email
                                + "\",\"password\":\"password123\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String registerToken = JsonPath.parse(reg).read("$.data.token", String.class);

        // 2. login → 201/200 with a fresh token
        String login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email
                                + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andReturn().getResponse().getContentAsString();
        String loginToken = JsonPath.parse(login).read("$.data.token", String.class);

        // 3. both tokens open protected endpoints
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + loginToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email));
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + registerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email));
        // /me returns the caller's own profile only
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + loginToken))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpointWithoutJwtReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors").exists());
        mockMvc.perform(get("/api/v1/classrooms"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard/student"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/ai/study-plans"))
                .andExpect(status().isUnauthorized());
        // public endpoints remain public
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@y.test\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized()); // bad-credentials path, not filter
    }

    @Test
    void invalidAndExpiredJwtReturn401() throws Exception {
        // garbage token
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer total-garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        // structurally JWT-like but unsigned/tampered
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer aaaa.bbbb.cccc"))
                .andExpect(status().isUnauthorized());
        // well-formed, correctly signed, but expired an hour ago
        String expired = Jwts.builder()
                .subject(uniqueEmail())
                .claim("userId", UUID.randomUUID().toString())
                .claim("role", "STUDENT")
                .issuedAt(new Date(System.currentTimeMillis() - 7_200_000L))
                .expiration(new Date(System.currentTimeMillis() - 3_600_000L))
                .signWith(Keys.hmacShaKeyFor(
                        JWT_SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }
}
