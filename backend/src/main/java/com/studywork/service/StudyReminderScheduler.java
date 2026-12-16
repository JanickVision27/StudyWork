package com.studywork.service;

import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StudyReminderScheduler {
    private final JdbcTemplate jdbc;

    public StudyReminderScheduler(JdbcTemplate jdbc) {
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
                  AND ((reminder_type = 'SAME_DAY' AND due_date::date = ?)
                    OR (reminder_type = 'DAY_BEFORE' AND due_date::date = ?))
                RETURNING student_id, title, due_date
            )
            INSERT INTO notifications (id, user_id, title, message, type, created_at, link_url)
            SELECT gen_random_uuid(), student_id, 'Study task reminder',
                   title || ' • ' || due_date::date, 'STUDY_TASK_REMINDER', CURRENT_TIMESTAMP, '/student/calendar'
            FROM due
            """, today, today.plusDays(1));
    }
}
