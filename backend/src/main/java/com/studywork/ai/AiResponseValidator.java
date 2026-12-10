package com.studywork.ai;

import com.studywork.dto.ai.AiPlanItemDto;
import com.studywork.dto.ai.BreakdownTaskSuggestion;
import com.studywork.exception.BusinessRuleException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Validates parsed AI output against the database truth (STEP 16/18/19):
 *
 * <ul>
 *   <li>task ids must exist and belong to the student (no fabricated ids),</li>
 *   <li>scheduled dates must lie inside the plan window,</li>
 *   <li>allocated hours must be positive and the daily total must respect
 *       {@code availableHoursPerDay},</li>
 *   <li>completed/cancelled tasks are never scheduled (they are simply not
 *       part of the allowed id set),</li>
 *   <li>marks (when present) must be within the valid range,</li>
 *   <li>breakdown suggestions must be non-empty with positive hours and a
 *       valid priority.</li>
 * </ul>
 *
 * <p>All violations throw {@link BusinessRuleException} (422) with a precise
 * message — invalid AI output never reaches the database.</p>
 */
@Component
public class AiResponseValidator {

    /** Breakdown suggestions: non-empty, sane fields, no fabrication. */
    public void validateBreakdownSuggestions(
            List<BreakdownTaskSuggestion> suggestions) {
        if (suggestions == null || suggestions.isEmpty()) {
            throw new BusinessRuleException(
                    "AI returned no task suggestions — please try again");
        }
        for (int i = 0; i < suggestions.size(); i++) {
            BreakdownTaskSuggestion s = suggestions.get(i);
            if (s == null || s.getTitle() == null || s.getTitle().isBlank()) {
                throw new BusinessRuleException(
                        "AI suggestion #" + (i + 1) + " is missing a title");
            }
            if (s.getEstimatedHours() == null
                    || s.getEstimatedHours().signum() <= 0) {
                throw new BusinessRuleException(
                        "AI suggestion '" + s.getTitle()
                                + "' must have estimatedHours > 0");
            }
            if (s.getSuggestedPriority() == null) {
                throw new BusinessRuleException(
                        "AI suggestion '" + s.getTitle()
                                + "' has an invalid priority (use LOW/MEDIUM/HIGH/URGENT)");
            }
            if (s.getSuggestedOrder() == null || s.getSuggestedOrder() < 1) {
                throw new BusinessRuleException(
                        "AI suggestion '" + s.getTitle()
                                + "' must have suggestedOrder >= 1");
            }
        }
    }

    /**
     * Study plan items: ids belong to {@code allowedTaskIds} (the student's
     * pending tasks), dates inside the window, positive hours, daily totals
     * within the limit.
     */
    public void validatePlanItems(List<AiPlanItemDto> items,
                                  Set<UUID> allowedTaskIds,
                                  LocalDate startDate, LocalDate endDate,
                                  BigDecimal availableHoursPerDay) {
        if (items == null || items.isEmpty()) {
            throw new BusinessRuleException(
                    "AI returned an empty study plan — please try again");
        }
        if (startDate == null || endDate == null || !startDate.isBefore(endDate)) {
            throw new BusinessRuleException("startDate must be before endDate");
        }
        if (availableHoursPerDay == null || availableHoursPerDay.signum() <= 0) {
            throw new BusinessRuleException("availableHoursPerDay must be greater than 0");
        }

        Set<UUID> seen = new HashSet<>();
        Map<LocalDate, BigDecimal> dailyTotals = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            AiPlanItemDto item = items.get(i);
            if (item == null || item.getTaskId() == null) {
                throw new BusinessRuleException(
                        "AI plan item #" + (i + 1) + " is missing a taskId");
            }
            if (!allowedTaskIds.contains(item.getTaskId())) {
                // Covers unknown, other students', and completed/cancelled tasks.
                throw new BusinessRuleException(
                        "AI tried to schedule an unknown or not-eligible task ("
                                + item.getTaskId() + ")");
            }
            if (!seen.add(item.getTaskId())) {
                throw new BusinessRuleException(
                        "AI scheduled the same task twice (" + item.getTaskId() + ")");
            }
            if (item.getScheduledDate() == null
                    || item.getScheduledDate().isBefore(startDate)
                    || item.getScheduledDate().isAfter(endDate)) {
                throw new BusinessRuleException(
                        "AI scheduled a task outside the plan window ("
                                + item.getScheduledDate() + ")");
            }
            if (item.getAllocatedHours() == null
                    || item.getAllocatedHours().signum() <= 0) {
                throw new BusinessRuleException(
                        "AI allocated non-positive hours for task " + item.getTaskId());
            }
            BigDecimal dayTotal = dailyTotals.getOrDefault(item.getScheduledDate(),
                    BigDecimal.ZERO).add(item.getAllocatedHours());
            if (dayTotal.compareTo(availableHoursPerDay) > 0) {
                throw new BusinessRuleException(
                        "AI plan exceeds the daily limit of " + availableHoursPerDay
                                + " hours on " + item.getScheduledDate());
            }
            dailyTotals.put(item.getScheduledDate(), dayTotal);
        }
    }

    /** Marks range check (used whenever AI output includes marks). */
    public void validateMarks(BigDecimal marks, BigDecimal maxMarks) {
        if (marks == null) {
            throw new BusinessRuleException("AI returned no marks value");
        }
        if (marks.signum() < 0
                || (maxMarks != null && marks.compareTo(maxMarks) > 0)) {
            throw new BusinessRuleException(
                    "AI returned marks outside the valid range (0.."
                            + maxMarks + ")");
        }
    }

    /** Explanation payloads must carry the core narrative fields. */
    public void validateExplanation(String simpleExplanation, String mainObjective) {
        if (simpleExplanation == null || simpleExplanation.isBlank()) {
            throw new BusinessRuleException(
                    "AI returned an explanation without a simpleExplanation");
        }
        if (mainObjective == null || mainObjective.isBlank()) {
            throw new BusinessRuleException(
                    "AI returned an explanation without a mainObjective");
        }
    }
}
