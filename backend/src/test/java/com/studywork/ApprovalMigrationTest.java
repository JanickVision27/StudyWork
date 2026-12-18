package com.studywork;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies V23/V24 against real pre-migration rows, not just an empty schema. */
class ApprovalMigrationTest {

    @Test
    void existingUsersAreGrandfatheredAndNewUsersDefaultToPending() {
        String database = "approval-" + UUID.randomUUID().toString().replace("-", "");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:" + database
                        + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa", "");
        dataSource.setDriverClassName("org.h2.Driver");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/h2-migration")
                .target("22")
                .load()
                .migrate();

        UUID existingId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password, role) "
                        + "VALUES (?, ?, ?, ?, ?)",
                existingId, "Legacy User", "legacy@example.com", "hash", "STUDENT");
        UUID classroomId = UUID.randomUUID();
        jdbc.update("INSERT INTO classrooms (id, class_name, join_code) VALUES (?, ?, ?)",
                classroomId, "Legacy classroom", "OLD123");

        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/h2-migration")
                .load()
                .migrate();

        String existingStatus = jdbc.queryForObject(
                "SELECT account_status FROM users WHERE id = ?", String.class, existingId);
        assertThat(existingStatus).isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject(
                "SELECT rejection_reason FROM users WHERE id = ?", String.class, existingId))
                .isNull();
        assertThat(jdbc.queryForObject(
                "SELECT join_code FROM classrooms WHERE id = ?", String.class, classroomId))
                .isEqualTo("OLD123");

        UUID newId = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, full_name, email, password, role) "
                        + "VALUES (?, ?, ?, ?, ?)",
                newId, "New User", "new@example.com", "hash", "TEACHER");
        assertThat(jdbc.queryForObject(
                "SELECT account_status FROM users WHERE id = ?", String.class, newId))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject(
                "SELECT rejection_reason FROM users WHERE id = ?", String.class, newId))
                .isNull();

        String rejectionReason = "Please complete the registration details";
        jdbc.update("UPDATE users SET account_status = 'REJECTED', rejection_reason = ? WHERE id = ?",
                rejectionReason, existingId);
        assertThat(jdbc.queryForObject(
                "SELECT rejection_reason FROM users WHERE id = ?", String.class, existingId))
                .isEqualTo(rejectionReason);

        // 24 prefix characters + dash + six suffix characters fits the new column.
        String longCode = "ABCDEFGHIJKLMNOPQRSTUVWX-7K2P9X";
        assertThat(longCode).hasSize(31);
        jdbc.update("INSERT INTO classrooms (id, class_name, join_code) VALUES (?, ?, ?)",
                UUID.randomUUID(), "Long code classroom", longCode);
        assertThat(jdbc.queryForObject(
                "SELECT join_code FROM classrooms WHERE class_name = 'Long code classroom'",
                String.class)).isEqualTo(longCode);
    }
}
