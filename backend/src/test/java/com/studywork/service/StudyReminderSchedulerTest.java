package com.studywork.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class StudyReminderSchedulerTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer brevo = MockRestServiceServer.bindTo(builder).build();
    private final EmailService email = new EmailService("unused", "sender@example.test", "StudyWork",
            "https://study.example.test/", builder);
    private final UUID key = UUID.randomUUID();
    private final LocalDate date = LocalDate.of(2030, 5, 1);

    @Test
    void usesConfiguredSenderOwnerAndEscapedPlannerDetails() {
        brevo.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(jsonPath("$.sender.name").value("StudyWork"))
                .andExpect(jsonPath("$.sender.email").value("sender@example.test"))
                .andExpect(jsonPath("$.to.length()").value(1))
                .andExpect(jsonPath("$.to[0].email").value("owner@example.test"))
                .andExpect(jsonPath("$.headers.idempotencyKey").value(key.toString()))
                .andExpect(jsonPath("$.htmlContent", containsString("Read &lt;notes&gt;")))
                .andExpect(jsonPath("$.htmlContent", containsString("2030-05-01")))
                .andExpect(jsonPath("$.htmlContent", containsString("45 minutes")))
                .andExpect(jsonPath("$.htmlContent", containsString("https://study.example.test/student/plans")))
                .andRespond(withStatus(HttpStatus.CREATED));
        assertThat(email.sendStudyTaskReminder("owner@example.test", "Read <notes>", date,
                new BigDecimal("0.75"), key)).isEqualTo(EmailService.Delivery.ACCEPTED);
        brevo.verify();
    }

    @Test
    void missingOrMalformedAddressesNeverCallBrevo() {
        for (String to : new String[]{null, "", "   ", "not-an-address", "a@example.test,b@example.test"}) {
            assertThat(email.sendStudyTaskReminder(to, "Read", date, null, key))
                    .isEqualTo(EmailService.Delivery.STOP);
        }
        brevo.verify();
    }

    @Test
    void retriesTransientResponsesButNotPermanentRejections() {
        for (var status : new HttpStatus[]{HttpStatus.TOO_MANY_REQUESTS, HttpStatus.SERVICE_UNAVAILABLE,
                HttpStatus.BAD_REQUEST}) {
            brevo.expect(jsonPath("$.headers.idempotencyKey").value(key.toString()))
                    .andRespond(withStatus(status));
        }
        for (var result : new EmailService.Delivery[]{EmailService.Delivery.RETRY,
                EmailService.Delivery.RETRY, EmailService.Delivery.STOP}) {
            assertThat(email.sendStudyTaskReminder("owner@example.test", "Read", date, null, key))
                    .isEqualTo(result);
        }
        brevo.verify();
    }

    @Test
    void persistsBellBeforeDispatchAndContinuesAfterTemporaryFailure() {
        var jdbc = mock(JdbcTemplate.class);
        var service = mock(EmailService.class);
        var scheduler = spy(new StudyReminderScheduler(jdbc, service));
        var today = LocalDate.now();
        var first = new StudyReminderScheduler.EmailClaim(UUID.randomUUID(), "one@example.test", "Read",
                today, BigDecimal.ONE, key, 1);
        var second = new StudyReminderScheduler.EmailClaim(UUID.randomUUID(), "two@example.test", "Write",
                today.plusDays(1), null, UUID.randomUUID(), 1);
        doReturn(first, second, null).when(scheduler).claimNext(any(LocalDate.class));
        when(service.sendStudyTaskReminder(first.email(), first.title(), today, first.hours(), key))
                .thenReturn(EmailService.Delivery.RETRY);
        when(service.sendStudyTaskReminder(second.email(), second.title(), second.date(), null, second.key()))
                .thenReturn(EmailService.Delivery.ACCEPTED);
        scheduler.deliver();
        var order = inOrder(jdbc, service);
        order.verify(jdbc).update(contains("INSERT INTO notifications"), eq(today), eq(today.plusDays(1)));
        order.verify(service).sendStudyTaskReminder(first.email(), first.title(), today, first.hours(), key);
        order.verify(jdbc).update(contains("SET reminder_email_sent"), eq(false), eq(true), eq(first.id()), eq(key), eq(1));
        order.verify(service).sendStudyTaskReminder(second.email(), second.title(), second.date(), null, second.key());
        order.verify(jdbc).update(contains("SET reminder_email_sent"), eq(true), eq(false), eq(second.id()), eq(second.key()), eq(1));
    }
}
