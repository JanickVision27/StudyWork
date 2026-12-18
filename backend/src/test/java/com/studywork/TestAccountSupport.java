package com.studywork;

import com.jayway.jsonpath.JsonPath;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.repository.UserRepository;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared fixture for feature tests that need an authenticated portal user.
 * It exercises the real registration and OTP endpoints, applies the administrator
 * decision in the repository, then logs in through the real authentication API.
 * Administrator HTTP behavior itself is covered separately by AdminApiTest.
 */
public final class TestAccountSupport {

    public static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    private TestAccountSupport() {
    }

    public record Account(String token, String email, String id) {
    }

    public static Account register(MockMvc mockMvc, UserRepository users,
                                   String role, String name) throws Exception {
        String email = "user-" + UUID.randomUUID() + "@studywork.test";
        String invitation = "TEACHER".equals(role)
                ? ",\"invitationCode\":\"" + TEACHER_CODE + "\"" : "";
        String body = """
                {"name":"%s","email":"%s","password":"password123","role":"%s"%s}
                """.formatted(name, email, role, invitation);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresVerification").value(true))
                .andExpect(jsonPath("$.data.requiresApproval").value(true))
                .andExpect(jsonPath("$.data.token").doesNotExist());

        String otp = users.findByEmail(email).orElseThrow().getVerificationOtp();
        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresApproval").value(true))
                .andExpect(jsonPath("$.data.user.emailVerified").value(true))
                .andExpect(jsonPath("$.data.user.accountStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.token").doesNotExist());

        // Re-read after the OTP request so no stale entity state is written back.
        User verified = users.findByEmail(email).orElseThrow();
        verified.setAccountStatus(AccountStatus.APPROVED);
        users.saveAndFlush(verified);

        String login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.accountStatus").value("APPROVED"))
                .andReturn().getResponse().getContentAsString();
        return new Account(
                JsonPath.parse(login).read("$.data.token", String.class),
                JsonPath.parse(login).read("$.data.user.email", String.class),
                JsonPath.parse(login).read("$.data.user.id", String.class));
    }

    public static String registerToken(MockMvc mockMvc, UserRepository users,
                                       String role, String name) throws Exception {
        return register(mockMvc, users, role, name).token();
    }
}
