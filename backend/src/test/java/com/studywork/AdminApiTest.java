package com.studywork;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.repository.UserRepository;
import com.studywork.security.JwtService;
import com.studywork.service.EmailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Administrator API, registration decisions, and account-gate integration tests. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;

    /** Prevents every decision-email path in this suite from using a real provider. */
    @MockBean private EmailService emailService;

    private record TestAccount(User user, String rawPassword) {
    }

    private TestAccount account(Role role, AccountStatus status, boolean verified) {
        String rawPassword = UUID.randomUUID().toString();
        User user = new User();
        user.setFullName(role.name() + " Review");
        user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@studywork.test");
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setAccountStatus(status);
        user.setEmailVerified(verified);
        user.setRejectionReason(status == AccountStatus.REJECTED ? "Existing review decision" : null);
        return new TestAccount(users.saveAndFlush(user), rawPassword);
    }

    private TestAccount admin() {
        return account(Role.ADMIN, AccountStatus.APPROVED, true);
    }

    private String token(TestAccount account) {
        return jwtService.generateToken(account.user());
    }

    private ResultActions reviewRequest(TestAccount admin, TestAccount target,
                                        String decision, String reason) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("status", decision);
        if (reason != null) body.put("reason", reason);
        return mockMvc.perform(patch("/api/v1/admin/users/" + target.user().getId() + "/approval")
                .header("Authorization", "Bearer " + token(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private void review(TestAccount admin, TestAccount target, String decision, String reason,
                        ResultMatcher expected) throws Exception {
        reviewRequest(admin, target, decision, reason).andExpect(expected);
    }

    private String login(TestAccount account) throws Exception {
        Map<String, String> body = Map.of(
                "email", account.user().getEmail(),
                "password", account.rawPassword());
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions adminLoginRequest(TestAccount account) throws Exception {
        Map<String, String> body = Map.of(
                "email", account.user().getEmail(),
                "password", account.rawPassword());
        return mockMvc.perform(post("/api/v1/auth/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    @Test
    void adminCanFilterPendingAndReceivesOnlyReviewFields() throws Exception {
        TestAccount admin = admin();
        TestAccount pending = account(Role.STUDENT, AccountStatus.PENDING, true);
        TestAccount approved = account(Role.TEACHER, AccountStatus.APPROVED, true);

        String response = mockMvc.perform(get("/api/v1/admin/users?status=PENDING")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> rows = JsonPath.read(response, "$.data[*]");
        assertThat(rows).isNotEmpty().allSatisfy(row -> {
            assertThat(row.get("accountStatus")).isEqualTo("PENDING");
            assertThat(row.get("role")).isIn("STUDENT", "TEACHER");
        });
        assertThat(rows).extracting(row -> row.get("email"))
                .contains(pending.user().getEmail())
                .doesNotContain(approved.user().getEmail(), admin.user().getEmail());

        Map<String, Object> reviewRow = rows.stream()
                .filter(row -> pending.user().getEmail().equals(row.get("email")))
                .findFirst().orElseThrow();
        assertThat(reviewRow).containsOnlyKeys(
                "id", "name", "email", "role", "emailVerified",
                "accountStatus", "createdAt", "rejectionReason");
    }

    @Test
    void studentsAndTeachersCannotCallAdminApis() throws Exception {
        TestAccount student = account(Role.STUDENT, AccountStatus.APPROVED, true);
        TestAccount teacher = account(Role.TEACHER, AccountStatus.APPROVED, true);
        TestAccount target = account(Role.STUDENT, AccountStatus.PENDING, true);

        for (TestAccount caller : List.of(student, teacher)) {
            mockMvc.perform(get("/api/v1/admin/users")
                            .header("Authorization", "Bearer " + token(caller)))
                    .andExpect(status().isForbidden());
            review(caller, target, "APPROVED", null, status().isForbidden());
        }
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminLoginAuthenticatesStoredAdminAndTokenCanReview() throws Exception {
        TestAccount admin = admin();
        String response = adminLoginRequest(admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("ADMIN"))
                .andReturn().getResponse().getContentAsString();
        String jwt = JsonPath.parse(response).read("$.data.token", String.class);
        assertThat(jwt).isNotBlank();

        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
    }

    @Test
    void adminLoginRejectsStoredNonAdminRoleWithoutIssuingToken() throws Exception {
        TestAccount student = account(Role.STUDENT, AccountStatus.APPROVED, true);
        TestAccount teacher = account(Role.TEACHER, AccountStatus.APPROVED, true);

        for (TestAccount account : List.of(student, teacher)) {
            adminLoginRequest(account)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.errors[0]").value("Administrator access required"))
                    .andExpect(jsonPath("$.data.token").doesNotExist());
        }
    }

    @Test
    void approvalRequiresVerifiedEmailThenAllowsNormalAccess() throws Exception {
        TestAccount admin = admin();
        TestAccount unverified = account(Role.STUDENT, AccountStatus.PENDING, false);
        review(admin, unverified, "APPROVED", null, status().isUnprocessableEntity());
        assertThat(users.findById(unverified.user().getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.PENDING);
        verifyNoInteractions(emailService);

        TestAccount verified = account(Role.TEACHER, AccountStatus.PENDING, true);
        review(admin, verified, "APPROVED", null, status().isOk());
        User saved = users.findById(verified.user().getId()).orElseThrow();
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
        assertThat(saved.getRejectionReason()).isNull();
        verify(emailService).sendRegistrationDecisionEmail(
                eq(saved.getEmail()), eq(saved.getFullName()), eq(AccountStatus.APPROVED), isNull());

        String login = login(verified);
        String jwt = JsonPath.parse(login).read("$.data.token", String.class);
        assertThat(jwt).isNotBlank();
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
    }

    @Test
    void rejectionRequiresReasonPersistsItAndBlocksLogin() throws Exception {
        TestAccount admin = admin();
        TestAccount pending = account(Role.STUDENT, AccountStatus.PENDING, true);
        review(admin, pending, "REJECTED", " ", status().isBadRequest());
        review(admin, pending, "REJECTED", "\u2003", status().isBadRequest());
        assertThat(users.findById(pending.user().getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.PENDING);
        verifyNoInteractions(emailService);

        String reason = "Please complete the registration details";
        review(admin, pending, "REJECTED", reason, status().isOk());
        User saved = users.findById(pending.user().getId()).orElseThrow();
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.REJECTED);
        assertThat(saved.getRejectionReason()).isEqualTo(reason);
        verify(emailService).sendRegistrationDecisionEmail(
                eq(saved.getEmail()), eq(saved.getFullName()), eq(AccountStatus.REJECTED), eq(reason));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", pending.user().getEmail(), "password", pending.rawPassword()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andExpect(jsonPath("$.accountStatus").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value(reason));

        // The explanation is disclosed only after valid credentials, never as
        // a public account-enumeration oracle.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", pending.user().getEmail(), "password", "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());
    }

    @Test
    void rejectionReasonIsTrimmedAndBounded() throws Exception {
        TestAccount admin = admin();
        TestAccount target = account(Role.STUDENT, AccountStatus.PENDING, true);
        review(admin, target, "REJECTED", "x".repeat(1001), status().isBadRequest());
        verifyNoInteractions(emailService);

        review(admin, target, "REJECTED", "  Duplicate registration  ", status().isOk());
        User saved = users.findById(target.user().getId()).orElseThrow();
        assertThat(saved.getRejectionReason()).isEqualTo("Duplicate registration");
        verify(emailService).sendRegistrationDecisionEmail(
                eq(saved.getEmail()), eq(saved.getFullName()),
                eq(AccountStatus.REJECTED), eq("Duplicate registration"));

        TestAccount boundary = account(Role.TEACHER, AccountStatus.PENDING, true);
        String maximumLengthReason = "x".repeat(1000);
        review(admin, boundary, "REJECTED", maximumLengthReason, status().isOk());
        assertThat(users.findById(boundary.user().getId()).orElseThrow().getRejectionReason())
                .isEqualTo(maximumLengthReason);
        verify(emailService).sendRegistrationDecisionEmail(
                eq(boundary.user().getEmail()), eq(boundary.user().getFullName()),
                eq(AccountStatus.REJECTED), eq(maximumLengthReason));
    }

    @Test
    void rejectedOtpResponseContainsReasonButNoToken() throws Exception {
        TestAccount rejected = account(Role.STUDENT, AccountStatus.REJECTED, false);
        rejected.user().setVerificationOtp("123456");
        rejected.user().setOtpExpiryTime(LocalDateTime.now().plusMinutes(5));
        users.saveAndFlush(rejected.user());

        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", rejected.user().getEmail(), "otp", "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresApproval").value(true))
                .andExpect(jsonPath("$.data.user.accountStatus").value("REJECTED"))
                .andExpect(jsonPath("$.data.user.rejectionReason").value("Existing review decision"))
                .andExpect(jsonPath("$.data.token").doesNotExist());
        verifyNoInteractions(emailService);
    }

    @Test
    void pendingAndRejectedAccountsCannotAccessProtectedApis() throws Exception {
        TestAccount pending = account(Role.STUDENT, AccountStatus.PENDING, true);
        TestAccount rejected = account(Role.TEACHER, AccountStatus.REJECTED, true);

        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + token(pending)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + token(rejected)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedDecisionsAreIdempotentAndConflictingDecisionsFail() throws Exception {
        TestAccount admin = admin();
        TestAccount approved = account(Role.STUDENT, AccountStatus.PENDING, true);
        review(admin, approved, "APPROVED", null, status().isOk());
        review(admin, approved, "APPROVED", null, status().isOk());
        verify(emailService, times(1)).sendRegistrationDecisionEmail(
                eq(approved.user().getEmail()), eq(approved.user().getFullName()),
                eq(AccountStatus.APPROVED), isNull());
        review(admin, approved, "REJECTED", "Conflicting decision", status().isConflict());
        assertThat(users.findById(approved.user().getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.APPROVED);
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token(approved)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountStatus").value("APPROVED"));
        verify(emailService, times(1)).sendRegistrationDecisionEmail(
                eq(approved.user().getEmail()), eq(approved.user().getFullName()),
                eq(AccountStatus.APPROVED), isNull());

        TestAccount rejected = account(Role.TEACHER, AccountStatus.PENDING, true);
        String reason = "Duplicate registration";
        review(admin, rejected, "REJECTED", reason, status().isOk());
        review(admin, rejected, "REJECTED", reason, status().isOk());
        review(admin, rejected, "REJECTED", null, status().isBadRequest());
        review(admin, rejected, "REJECTED", "A different reason", status().isConflict());
        review(admin, rejected, "APPROVED", null, status().isConflict());
        User saved = users.findById(rejected.user().getId()).orElseThrow();
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.REJECTED);
        assertThat(saved.getRejectionReason()).isEqualTo(reason);
        verify(emailService, times(1)).sendRegistrationDecisionEmail(
                eq(rejected.user().getEmail()), eq(rejected.user().getFullName()),
                eq(AccountStatus.REJECTED), eq(reason));
    }

    @Test
    void concurrentConflictingDecisionsHaveOneWinnerAndOneConflict() throws Exception {
        TestAccount admin = admin();
        TestAccount target = account(Role.STUDENT, AccountStatus.PENDING, true);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        List<Integer> statuses;
        try {
            Future<Integer> approval = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Start barrier timed out");
                return reviewRequest(admin, target, "APPROVED", null)
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> rejection = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Start barrier timed out");
                return reviewRequest(admin, target, "REJECTED", "Concurrent review")
                        .andReturn().getResponse().getStatus();
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            statuses = List.of(
                    approval.get(20, TimeUnit.SECONDS),
                    rejection.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        User saved = users.findById(target.user().getId()).orElseThrow();
        ArgumentCaptor<AccountStatus> sentDecision = ArgumentCaptor.forClass(AccountStatus.class);
        ArgumentCaptor<String> sentReason = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).sendRegistrationDecisionEmail(
                eq(target.user().getEmail()), eq(target.user().getFullName()),
                sentDecision.capture(), sentReason.capture());
        assertThat(saved.getAccountStatus()).isEqualTo(sentDecision.getValue());
        if (sentDecision.getValue() == AccountStatus.APPROVED) {
            assertThat(saved.getRejectionReason()).isNull();
            assertThat(sentReason.getValue()).isNull();
        } else {
            assertThat(saved.getRejectionReason()).isEqualTo("Concurrent review");
            assertThat(sentReason.getValue()).isEqualTo("Concurrent review");
        }
    }

    @Test
    void notificationFailureDoesNotRollBackTheDecision() throws Exception {
        TestAccount admin = admin();
        TestAccount target = account(Role.STUDENT, AccountStatus.PENDING, true);
        doThrow(new IllegalStateException("provider unavailable")).when(emailService)
                .sendRegistrationDecisionEmail(
                        anyString(), anyString(), eq(AccountStatus.REJECTED), anyString());

        review(admin, target, "REJECTED", "Duplicate registration", status().isOk());

        User saved = users.findById(target.user().getId()).orElseThrow();
        assertThat(saved.getAccountStatus()).isEqualTo(AccountStatus.REJECTED);
        assertThat(saved.getRejectionReason()).isEqualTo("Duplicate registration");
    }

    @Test
    void invalidDecisionsAndStatusFiltersReturn400() throws Exception {
        TestAccount admin = admin();
        TestAccount target = account(Role.STUDENT, AccountStatus.PENDING, true);

        mockMvc.perform(get("/api/v1/admin/users?status=NOT_A_STATUS")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        review(admin, target, "PENDING", null, status().isBadRequest());
        review(admin, target, "NOT_A_STATUS", null, status().isBadRequest());
        verifyNoInteractions(emailService);
        assertThat(users.findById(target.user().getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.PENDING);
    }

    @Test
    void adminCannotReviewAnotherAdmin() throws Exception {
        TestAccount admin = admin();
        TestAccount otherAdmin = admin();
        review(admin, otherAdmin, "REJECTED", "Not a portal registration", status().isForbidden());
        verifyNoInteractions(emailService);
    }

    @Test
    void adminHasSharedProfileAccessButNoPortalApiPrivileges() throws Exception {
        TestAccount admin = admin();
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"));
        mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + token(admin)))
                .andExpect(status().isForbidden());
    }
}
