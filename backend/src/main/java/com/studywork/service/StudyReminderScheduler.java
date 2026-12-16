package com.studywork.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StudyReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(StudyReminderScheduler.class);
    private final JdbcTemplate jdbc;
    private final EmailService emails;

    public StudyReminderScheduler(JdbcTemplate jdbc, EmailService emails) {
        this.emails = emails;
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelay = 300000)
    public void deliver() {
        LocalDate today = LocalDate.now();
        // Claim and notify in one PostgreSQL statement, even across multiple workers.
        jdbc.update("""
            WITH due AS (
                UPDATE study_tasks SET reminder_sent = true
                WHERE NOT reminder_sent AND status IN ('TODO', 'IN_PROGRESS')
                  AND student_id IN (SELECT id FROM users WHERE role = 'STUDENT')
                  AND ((reminder_type = 'SAME_DAY' AND due_date::date = ?)
                    OR (reminder_type = 'DAY_BEFORE' AND due_date::date = ?))
                RETURNING student_id, title, due_date
            )
            INSERT INTO notifications (id, user_id, title, message, type, created_at, link_url)
            SELECT gen_random_uuid(), student_id, 'Study task reminder',
                   title || ' • ' || due_date::date, 'STUDY_TASK_REMINDER', CURRENT_TIMESTAMP, '/student/calendar'
            FROM due
            """, today, today.plusDays(1));
        // No surrounding transaction: bell persistence and each lease commit before HTTP.
        while (true) {
            EmailClaim claim = claimNext(today);
            if (claim == null) return;
            EmailService.Delivery result;
            try {
                result = emails.sendStudyTaskReminder(claim.email(), claim.title(), claim.date(),
                        claim.hours(), claim.key());
            } catch (RuntimeException failure) {
                result = EmailService.Delivery.RETRY;
            }
            if (result != EmailService.Delivery.ACCEPTED) {
                log.warn("Study reminder email status={} attempt={}/3", result, claim.attempt());
            }
            finish(claim, result);
        }
    }

    record EmailClaim(UUID id, String email, String title, LocalDate date,
                      BigDecimal hours, UUID key, int attempt) {}

    // Claim one at a time so no queued message can outlive its lease. After a crash
    // the next poll can retry with the same Brevo key. Never retry outside the due day.
    EmailClaim claimNext(LocalDate today) {
        var claims = jdbc.query("""
            WITH candidate AS (
                SELECT t.id, u.email FROM study_tasks t JOIN users u ON u.id = t.student_id
                WHERE u.role = 'STUDENT' AND t.status IN ('TODO', 'IN_PROGRESS')
                  AND NOT t.reminder_email_sent AND t.reminder_email_attempts < 3
                  AND (t.reminder_email_attempts = 0 OR t.reminder_email_retry_at <= CURRENT_TIMESTAMP)
                  AND ((t.reminder_type = 'SAME_DAY' AND t.due_date::date = ?)
                    OR (t.reminder_type = 'DAY_BEFORE' AND t.due_date::date = ?))
                ORDER BY t.id LIMIT 1 FOR UPDATE OF t SKIP LOCKED
            )
            UPDATE study_tasks t SET reminder_email_attempts = t.reminder_email_attempts + 1,
                reminder_email_key = COALESCE(t.reminder_email_key, gen_random_uuid()),
                reminder_email_retry_at = CURRENT_TIMESTAMP + INTERVAL '5 minutes'
            FROM candidate c WHERE t.id = c.id
            RETURNING t.id, c.email, t.title, t.due_date::date AS scheduled_date,
                      t.estimated_hours, t.reminder_email_key, t.reminder_email_attempts
            """, (rs, row) -> new EmailClaim(rs.getObject("id", UUID.class), rs.getString("email"),
                    rs.getString("title"), rs.getObject("scheduled_date", LocalDate.class),
                    rs.getBigDecimal("estimated_hours"), rs.getObject("reminder_email_key", UUID.class),
                    rs.getInt("reminder_email_attempts")), today, today.plusDays(1));
        return claims.isEmpty() ? null : claims.getFirst();
    }

    private void finish(EmailClaim claim, EmailService.Delivery result) {
        // A reschedule or preference change clears the key. An old HTTP response
        // must never acknowledge a new reminder or overwrite a later attempt.
        jdbc.update("""
            UPDATE study_tasks SET reminder_email_sent = ?,
                reminder_email_retry_at = CASE WHEN ? AND reminder_email_attempts < 3
                    THEN reminder_email_retry_at ELSE NULL END
            WHERE id = ? AND reminder_email_key = ? AND reminder_email_attempts = ?
            """, result == EmailService.Delivery.ACCEPTED, result == EmailService.Delivery.RETRY,
                claim.id(), claim.key(), claim.attempt());
    }
}
