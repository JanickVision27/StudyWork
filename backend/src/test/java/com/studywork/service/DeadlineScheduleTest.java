package com.studywork.service;

import com.studywork.dto.response.PlannerDraft;
import com.studywork.exception.BadRequestException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class DeadlineScheduleTest {
    private static final String REQUEST = """
            : Create a realistic study plan for my two assignments. My Software Engineering Case Study is due on 5 January 2027, and my SDLC Model Comparison Report is due on 8 January 2027. I can study for 2 hours per day, Monday to Saturday. Prioritize the earlier deadline, distribute the work across the available days, and leave enough time for reviewing and completing each assignment. Do not schedule study sessions on Sundays.
            """;

    @Test
    void respectsIndividualDeadlinesAndSharedDailyBudget() {
        var original = new PlannerDraft();
        original.setStartDate(LocalDate.of(2026, 12, 16));
        original.setEndDate(LocalDate.of(2026, 12, 22));
        var plan = DeadlineSchedule.build(original, REQUEST).draft();
        assertThat(plan.getEndDate()).isEqualTo(LocalDate.of(2027, 1, 8));
        assertThat(plan.getAssignmentTitle()).isEqualTo("Software Engineering Case Study & SDLC Model Comparison Report");
        assertThat(plan.getDays()).hasSize(20);
        int reviews = 0;
        for (var day : plan.getDays()) {
            assertThat(day.getDate().getDayOfWeek()).isNotEqualTo(DayOfWeek.SUNDAY);
            assertThat(day.getTasks().stream().mapToInt(t -> t.getDurationMinutes()).sum()).isEqualTo(120);
            if (day.getTasks().size() == 2) {
                assertThat(day.getTasks().getFirst().getDurationMinutes())
                        .isGreaterThan(day.getTasks().getLast().getDurationMinutes());
            }
            for (var task : day.getTasks()) {
                int dueDay = task.getTitle().contains("Case Study") ? 5 : 8;
                assertThat(day.getDate()).isBefore(LocalDate.of(2027, 1, dueDay));
                if (task.getTitle().startsWith("Review")) reviews++;
                assertThat(task.getGuideSteps()).isNotEmpty();
            }
        }
        assertThat(reviews).isEqualTo(2);
    }

    @Test
    void rejectsImpossibleSchedulesAndLeavesOrdinaryTweaksToAi() {
        var original = new PlannerDraft();
        original.setStartDate(LocalDate.of(2027, 1, 6));
        assertThatThrownBy(() -> DeadlineSchedule.build(original, REQUEST)).isInstanceOf(BadRequestException.class);
        assertThat(DeadlineSchedule.build(original, "Shorten all sessions to 30 minutes")).isNull();
    }
}
