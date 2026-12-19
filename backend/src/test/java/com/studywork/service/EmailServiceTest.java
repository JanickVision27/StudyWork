package com.studywork.service;

import com.studywork.enums.AccountStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.UUID;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class EmailServiceTest {

    @Test
    void otpTemplateDoesNotTreatCssPercentagesAsFormatTokens() {
        EmailService emailService = new EmailService("", "", "StudyWork");

        assertDoesNotThrow(() -> emailService.sendOtpEmail("student@example.test", "A <Student>", "123456"));
    }

    @Test
    void rejectionDecisionEmailContainsTheEscapedReason() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var emails = new EmailService("unused", "sender@example.test", "StudyWork",
                "https://study.example.test/", builder);
        server.expect(jsonPath("$.to[0].email").value("student@example.test"))
                .andExpect(jsonPath("$.subject", containsString("registration decision")))
                .andExpect(jsonPath("$.htmlContent",
                        containsString("Missing &lt;ID&gt; &amp; supporting notes")))
                .andRespond(withStatus(HttpStatus.CREATED));

        emails.sendRegistrationDecisionEmail("student@example.test", "Student",
                AccountStatus.REJECTED, "Missing <ID> & supporting notes");

        server.verify();
    }

    @Test
    void newRegistrationEmailIsAddressedToAdminAndEscapesApplicantDetails() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var emails = new EmailService("unused", "sender@example.test", "StudyWork",
                "https://study.example.test/", builder);
        server.expect(jsonPath("$.to[0].email").value("admin@example.test"))
                .andExpect(jsonPath("$.subject", containsString("New StudyWork registration")))
                .andExpect(jsonPath("$.htmlContent", containsString("New registration for review")))
                .andExpect(jsonPath("$.htmlContent", containsString("A &lt;Student&gt;")))
                .andExpect(jsonPath("$.htmlContent", containsString("https://study.example.test/admin")))
                .andRespond(withStatus(HttpStatus.CREATED));

        emails.sendNewRegistrationAdminEmail("admin@example.test", "Admin",
                "A <Student>", "student@example.test", "STUDENT");

        server.verify();
    }

    @Test
    void submissionAndUpdatedGradeUseBrevoWithDifferentRecipients() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var emails = new EmailService("unused", "sender@example.test", "StudyWork",
                "https://study.example.test/", builder);
        UUID id = UUID.randomUUID();
        server.expect(jsonPath("$.to[0].email").value("teacher@example.test"))
                .andExpect(jsonPath("$.htmlContent", containsString("/teacher/assignments/" + id + "/submissions")))
                .andExpect(jsonPath("$.htmlContent", containsString("Lab &amp; report")))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(jsonPath("$.to[0].email").value("student@example.test"))
                .andExpect(jsonPath("$.subject", containsString("Marks updated")))
                .andExpect(jsonPath("$.htmlContent", containsString("44.5 / 50")))
                .andExpect(jsonPath("$.htmlContent", containsString("Revised feedback")))
                .andRespond(withStatus(HttpStatus.CREATED));
        emails.sendTeacherSubmissionEmail("teacher@example.test", "Student", "Lab & report", "A", id);
        emails.sendGradePublishedEmail("student@example.test", "Student", "Lab", "A",
                new BigDecimal("44.5"), BigDecimal.valueOf(50), "Revised feedback", true);
        server.verify();
    }
}
