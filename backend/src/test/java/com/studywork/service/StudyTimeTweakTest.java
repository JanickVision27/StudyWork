package com.studywork.service;

import com.studywork.dto.response.PlannerDraft;
import com.studywork.exception.BadRequestException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class StudyTimeTweakTest {
    private PlannerDraft draft() {
        var draft = new PlannerDraft();
        draft.setAvailableHoursPerDay(BigDecimal.ONE);
        for (int i = 17; i <= 24; i++) {
            var day = new PlannerDraft.PlannerDay();
            day.setDate(LocalDate.of(2026, 12, i));
            for (int j = 0; j < 2; j++) {
                var task = new PlannerDraft.PlannerTask();
                task.setDurationMinutes(30);
                day.getTasks().add(task);
            }
            draft.getDays().add(day);
        }
        return draft;
    }

    @Test void changesOldLimitAndRemovesSunday() {
        var result = StudyTimeTweak.apply(draft(), "can you change those task into 3 hrs but make sure to remove the task on sunday because sunday is rest day");
        assertThat(result.draft().getAvailableHoursPerDay()).isEqualByComparingTo("3");
        assertThat(result.draft().getDays()).hasSize(7).allSatisfy(day -> {
            assertThat(day.getDate().getDayOfWeek()).isNotEqualTo(DayOfWeek.SUNDAY);
            assertThat(day.getTasks()).extracting(PlannerDraft.PlannerTask::getDurationMinutes).containsExactly(90, 90);
        });
    }

    @Test void acceptsEveryTaskWordingAsADailyTotalAndRemovesSunday() {
        var result = StudyTimeTweak.apply(draft(), "make it every task 3 hrs and remove the task on sunday");

        assertThat(result).isNotNull();
        assertThat(result.draft().getAvailableHoursPerDay()).isEqualByComparingTo("3");
        assertThat(result.draft().getDays()).hasSize(7).allSatisfy(day -> {
            assertThat(day.getDate().getDayOfWeek()).isNotEqualTo(DayOfWeek.SUNDAY);
            assertThat(day.getTasks()).extracting(PlannerDraft.PlannerTask::getDurationMinutes).containsExactly(90, 90);
        });
        assertThat(result.assistantMessage()).contains("3 hours total per study day").contains("Removed tasks on Sundays");
    }

    @Test void leavesUnrelatedRequestsToAiAndRejectsImpossibleTotals() {
        assertThat(StudyTimeTweak.apply(draft(), "Move Sunday tasks to Monday")).isNull();
        assertThatThrownBy(() -> StudyTimeTweak.apply(draft(), "Set my plan to 0.25 hours per day"))
                .isInstanceOf(BadRequestException.class);
    }
}
