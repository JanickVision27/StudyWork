package com.studywork;

import com.jayway.jsonpath.JsonPath;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full HTTP tests for registration → email verification → admin approval → JWT. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@studywork.test";
    }

    private String registrationBody(String email, String password, String role, String invitation) {
        return """
                {"name":"Test User","email":"%s","password":"%s","role":"%s"%s}
                """.formatted(email, password, role, invitation == null
                ? "" : ",\"invitationCode\":\"" + invitation + "\"");
    }

    private String register(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody(email, "password123", "STUDENT", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.requiresVerification").value(true))
                .andExpect(jsonPath("$.data.requiresApproval").value(true))
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        User user = users.findByEmail(email).orElseThrow();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.PENDING);
        assertThat(user.isEmailVerified()).isFalse();
        return response;
    }

    private String verify(String email) throws Exception {
        String otp = users.findByEmail(email).orElseThrow().getVerificationOtp();
        return mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void setStatus(String email, AccountStatus status) {
        User user = users.findByEmail(email).orElseThrow();
        user.setAccountStatus(status);
        users.saveAndFlush(user);
    }

    private String login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andReturn().getResponse().getContentAsString();
    }

    private String approvedToken(String email) throws Exception {
        register(email);
        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\""
                                + users.findByEmail(email).orElseThrow().getVerificationOtp() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresApproval").value(true))
                .andExpect(jsonPath("$.data.user.emailVerified").value(true))
                .andExpect(jsonPath("$.data.token").doesNotExist());
        setStatus(email, AccountStatus.APPROVED);
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andExpect(jsonPath("$.data.requiresApproval").value(false))
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andExpect(jsonPath("$.data.user.accountStatus").value("APPROVED"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.token", String.class);
    }

    @Test
    void registrationStartsVerificationWithoutCreatingSession() throws Exception {
        register(uniqueEmail());
    }

    @Test
    void duplicateVerifiedEmailReturns409() throws Exception {
        String email = uniqueEmail();
        approvedToken(email);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody(email, "password123", "STUDENT", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void teacherInvitationCodeRemainsAnAdditionalRegistrationGate() throws Exception {
        String email = uniqueEmail();
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody(email, "password123", "TEACHER", null)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody(email, "password123", "TEACHER", TEACHER_CODE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresVerification").value(true))
                .andExpect(jsonPath("$.data.requiresApproval").value(true));
        assertThat(users.findByEmail(email).orElseThrow().getRole().name()).isEqualTo("TEACHER");
    }

    @Test
    void publicRegistrationCannotSelectAdminOrUnknownRole() throws Exception {
        for (String role : new String[]{"ADMIN", "ROBOT"}) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registrationBody(uniqueEmail(), "password123", role, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false));
        }
    }

    @Test
    void weakPasswordReturns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationBody(uniqueEmail(), "short", "STUDENT", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void pendingUserCannotLoginBeforeOrAfterEmailVerification() throws Exception {
        String email = uniqueEmail();
        register(email);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requiresVerification").value(true));

        String verification = verify(email);
        java.util.Map<String, Object> data = JsonPath.parse(verification).read("$.data", java.util.Map.class);
        assertThat(data.get("token")).isNull();
        assertThat(data.get("requiresApproval")).isEqualTo(true);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andExpect(jsonPath("$.accountStatus").value("PENDING"))
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void rejectedUserCannotLogin() throws Exception {
        String email = uniqueEmail();
        register(email);
        verify(email);
        setStatus(email, AccountStatus.REJECTED);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andExpect(jsonPath("$.accountStatus").value("REJECTED"));
    }

    @Test
    void grandfatheredApprovedAccountReceivesTokenAfterOtp() throws Exception {
        String email = uniqueEmail();
        register(email);
        setStatus(email, AccountStatus.APPROVED);

        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\""
                                + users.findByEmail(email).orElseThrow().getVerificationOtp() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.requiresApproval").value(false));
    }

    @Test
    void approvedUserCanAccessMeAndUpdateProfile() throws Exception {
        String email = uniqueEmail();
        String token = approvedToken(email);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andExpect(jsonPath("$.data.accountStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        mockMvc.perform(put("/api/v1/auth/profile")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Renamed Student\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed Student"));
    }

    @Test
    void wrongPasswordAndMissingOrGarbageTokenReturn401() throws Exception {
        String email = uniqueEmail();
        approvedToken(email);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }
}
