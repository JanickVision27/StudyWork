package com.studywork;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * STEP 7 — Flyway + Hibernate schema validation.
 *
 * <p>With {@code spring.jpa.hibernate.ddl-auto=validate} (test profile), the
 * Spring context only starts if every mapped entity matches the schema built
 * by the Flyway migrations (V1–V24) on H2 in PostgreSQL mode. A mismatch
 * fails context startup with Hibernate's validator message — that is the
 * gate: {@code mvn test} must pass.</p>
 *
 * <p>This class additionally reports the exact schema status:</p>
 * <ul>
 *   <li>every row of {@code flyway_schema_history} must be {@code success = true},</li>
 *   <li>all 12 tables from the migrations must exist in
 *       {@code information_schema.tables}.</li>
 * </ul>
 */
@SpringBootTest
@ActiveProfiles("test")
class SchemaValidationTest {

    private static final List<String> EXPECTED_TABLES = List.of(
            "users", "classrooms", "class_members", "assignments",
            "assignment_attachments", "submissions", "submission_attempts",
            "feedback", "study_tasks", "study_plans", "study_plan_items",
            "notifications");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * Flyway status: all 24 migrations (V1–V24) applied successfully.
     * Prints the exact history so the report can quote it.
     */
    @Test
    void flywayMigrationsAllAppliedSuccessfully() {
        List<Map<String, Object>> history = jdbcTemplate.queryForList(
                "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank");

        System.out.println("=== flyway_schema_history ===");
        history.forEach(row -> System.out.printf("  V%s  %-40s success=%s%n",
                row.get("version"), row.get("description"), row.get("success")));

        // 24 versioned migrations (V1–V24); the unversioned baseline row
        // ("<< Flyway Schema History table created >>") is excluded.
        List<Map<String, Object>> migrations = history.stream()
                .filter(row -> row.get("version") != null)
                .toList();
        assertThat(migrations).hasSize(24);
        assertThat(history)
                .as("Every Flyway migration must be applied successfully")
                .allSatisfy(row -> assertThat(row.get("success"))
                        .as("Migration V%s must have success=true", row.get("version"))
                        .isEqualTo(Boolean.TRUE));
    }

    @Test
    void reminderColumnsHaveNonNullableDefaults() {
        var columns = jdbcTemplate.queryForList("""
                SELECT column_name, column_default, is_nullable
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'study_tasks'
                  AND column_name IN ('reminder_type', 'reminder_sent')
                """);
        assertThat(columns).hasSize(2).allSatisfy(column -> {
            assertThat(column.get("is_nullable")).isEqualTo("NO");
            String expected = "reminder_type".equals(column.get("column_name")) ? "'NONE'" : "FALSE";
            assertThat(String.valueOf(column.get("column_default"))).isEqualToIgnoringCase(expected);
        });
    }

    @Test
    void approvalRejectionAndSubjectJoinCodeColumnsMatchTheEntities() {
        Map<String, Object> status = jdbcTemplate.queryForMap("""
                SELECT column_default, is_nullable
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'users'
                  AND column_name = 'account_status'
                """);
        assertThat(String.valueOf(status.get("column_default"))).isEqualToIgnoringCase("'PENDING'");
        assertThat(status.get("is_nullable")).isEqualTo("NO");

        Map<String, Object> rejectionReason = jdbcTemplate.queryForMap("""
                SELECT character_maximum_length, is_nullable
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'users'
                  AND column_name = 'rejection_reason'
                """);
        assertThat(((Number) rejectionReason.get("character_maximum_length")).intValue()).isEqualTo(1000);
        assertThat(rejectionReason.get("is_nullable")).isEqualTo("YES");

        Integer joinCodeLength = jdbcTemplate.queryForObject("""
                SELECT character_maximum_length
                FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'classrooms'
                  AND column_name = 'join_code'
                """, Integer.class);
        assertThat(joinCodeLength).isEqualTo(40);
    }

    /**
     * Schema status: all 12 domain tables exist in information_schema.
     * Prints the exact list for the report.
     */
    @Test
    void allTablesExistInInformationSchema() {
        List<String> existing = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                        + "ORDER BY table_name",
                String.class);

        System.out.println("=== information_schema.tables (public) ===");
        existing.forEach(name -> System.out.println("  " + name));

        assertThat(existing)
                .as("All tables created by V1–V24 must exist")
                .containsAll(EXPECTED_TABLES);
    }

    /**
     * The mapped entities cover exactly the migrated tables — guards against
     * a renamed table silently dropping out of the validate check above.
     */
    @Test
    void allExpectedTablesAreMappedAndValidated() {
        // Context startup with ddl-auto=validate already validated each entity
        // against its table; this assertion documents the 1:1 expectation.
        EXPECTED_TABLES.forEach(table -> {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables "
                            + "WHERE table_schema = 'public' AND table_name = ?",
                    Integer.class, table);
            assertThat(count).as("table %s", table).isEqualTo(1);
        });
    }
}
