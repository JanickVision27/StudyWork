package com.studywork;

import com.jayway.jsonpath.JsonPath;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.repository.UserRepository;
import com.studywork.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Administrator API, account gates and immediate JWT revocation tests. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User account(Role role, AccountStatus status, boolean verified) {
        User user = new User();
        user.setFullName(role.name() + " Test");
        user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@studywork.test");
        user.setPassword(passwordEncoder.encode("password123"));
        user.setRole(role);
        user.setAccountStatus(status);
        user.setEmailVerified(verified);
        return users.saveAndFlush(user);
    }

    private User admin() {
        return account(Role.ADMIN, AccountStatus.APPROVED, true);
    }

    private String token(User user) {
        return jwtService.generateToken(user);
    }

    private void review(User admin, User target, String decision,
                        org.springframework.test.web.servlet.ResultMatcher expected) throws Exception {
        mockMvc.perform(patch("/api/v1/admin/users/" + target.getId() + "/approval")
                        .header("Authorization", "Bearer " + token(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + decision + "\"}"))
                .andExpect(expected);
    }

    @Test
    void onlyAdminCanListStudentAndTeacherAccounts() throws Exception {
        User admin = admin();
        User student = account(Role.STUDENT, AccountStatus.APPROVED, true);

        String response = mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn().getResponse().getContentAsString();
        List<String> emails = JsonPath.read(response, "$.data[*].email");
        List<String> roles = JsonPath.read(response, "$.data[*].role");
        assertThat(emails).contains(student.getEmail()).doesNotContain(admin.getEmail());
        assertThat(roles).contains("STUDENT").doesNotContain("ADMIN");

        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + token(student)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void approvalRequiresVerifiedEmailThenAllowsLogin() throws Exception {
        User admin = admin();
        User unverified = account(Role.STUDENT, AccountStatus.PENDING, false);
        review(admin, unverified, "APPROVED", status().isUnprocessableEntity());
        assertThat(users.findById(unverified.getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.PENDING);

        User verified = account(Role.TEACHER, AccountStatus.PENDING, true);
        review(admin, verified, "APPROVED", status().isOk());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + verified.getEmail()
                                + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("TEACHER"))
                .andExpect(jsonPath("$.data.user.accountStatus").value("APPROVED"));
    }

    @Test
    void rejectionImmediatelyRevokesExistingJwtAndBlocksLogin() throws Exception {
        User admin = admin();
        User student = account(Role.STUDENT, AccountStatus.APPROVED, true);
        String existingToken = token(student);
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + existingToken))
                .andExpect(status().isOk());

        review(admin, student, "REJECTED", status().isOk());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + existingToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + student.getEmail()
                                + "\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andExpect(jsonPath("$.accountStatus").value("REJECTED"));
    }

    @Test
    void pendingAndUnverifiedTokensNeverAuthenticate() throws Exception {
        User pending = account(Role.STUDENT, AccountStatus.PENDING, true);
        User unverified = account(Role.STUDENT, AccountStatus.APPROVED, false);
        for (User user : new User[]{pending, unverified}) {
            mockMvc.perform(get("/api/v1/auth/me")
                            .header("Authorization", "Bearer " + token(user)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void adminHasSharedProfileAccessButNoStudentOrTeacherApiPrivileges() throws Exception {
        User admin = admin();
        String adminToken = token(admin);
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotReviewAnotherAdminOrSetPendingDecision() throws Exception {
        User admin = admin();
        User otherAdmin = admin();
        review(admin, otherAdmin, "REJECTED", status().isForbidden());

        User student = account(Role.STUDENT, AccountStatus.PENDING, true);
        review(admin, student, "PENDING", status().isBadRequest());
    }
}
