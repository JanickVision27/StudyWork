package com.studywork.service;

import com.studywork.dto.response.PlannerChatResponse;
import com.studywork.dto.response.PlannerDraft;
import com.studywork.dto.response.PlannerDraft.PlannerTask;
import com.studywork.exception.BadRequestException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Only handle complete, unambiguous schedule edits here. Leave other requests to AI. */
final class StudyTimeTweak {
    private static final String HOURS = "(\\d{1,2}(?:\\.\\d{1,2})?)\\s*(?:hours?|hrs?|h)";
    private static final Pattern DAILY = Pattern.compile("\\b" + HOURS + " (?:per day|a day|daily)\\b");
    private static final Pattern RESIZE = Pattern.compile(
            "(?:(?:please|can you|could you) )?(?:change|make|set|adjust) "
            + "(?:it )?(?:(?:those|these|my|the|all|every) )?(?:tasks?|plan|study time|daily hours|daily limit|schedule) "
            + "(?:(?:into|to|for) )?" + HOURS + "(?: per day| a day| daily)?");
    private static final Pattern REST = Pattern.compile(
            "(?:^| (?:but |and )?)(?:make sure to )?(?:remove|skip|delete) "
            + "(?:(?:the |all )?tasks? (?:on |from )?)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?"
            + "(?: because (?:\\1|it) is (?:a |my )?rest day)?$");

    private static String normalize(String prompt) {
        return prompt.toLowerCase(Locale.ROOT).replaceAll("[,!?]|\\.$", " ").trim().replaceAll("\\s+", " ");
    }

    private static BigDecimal hours(String value) {
        var amount = new BigDecimal(value);
        if (amount.compareTo(new BigDecimal("0.25")) < 0 || amount.compareTo(BigDecimal.valueOf(24)) > 0
                || amount.multiply(BigDecimal.valueOf(60)).stripTrailingZeros().scale() > 0)
            throw new BadRequestException("Choose 15 minutes to 24 hours per day, in whole minutes.");
        return amount;
    }

    static PlannerChatResponse apply(PlannerDraft draft, String prompt) {
        String text = normalize(prompt);
        var rest = REST.matcher(text);
        DayOfWeek off = null;
        if (rest.find()) {
            off = DayOfWeek.valueOf(rest.group(1).toUpperCase(Locale.ROOT));
            text = text.substring(0, rest.start()).trim();
        }
        var resize = RESIZE.matcher(text);
        var daily = DAILY.matcher(text.replaceFirst("^(?:i can study |i have |study |i can only study )", ""));
        BigDecimal limit = null;
        if (resize.matches()) limit = hours(resize.group(1));
        else if (daily.matches()) limit = hours(daily.group(1));
        else if (!text.isEmpty() || off == null) return null;

        Map<LocalDate, List<PlannerTask>> groups = new LinkedHashMap<>();
        for (var day : draft.getDays()) {
            if (day.getDate().getDayOfWeek() != off && !day.getTasks().isEmpty())
                groups.computeIfAbsent(day.getDate(), key -> new ArrayList<>()).addAll(day.getTasks());
        }
        if (groups.isEmpty()) throw new BadRequestException(
                "That would remove every task. Move a task to a study day first.");
        if (limit != null) {
            int minutes = limit.multiply(BigDecimal.valueOf(60)).intValueExact();
            for (var tasks : groups.values()) {
                if (minutes < 15 * tasks.size() || minutes > 240 * tasks.size())
                    throw new BadRequestException("That daily total doesn't fit the current tasks. Each task needs 15–240 minutes. Ask to split or merge tasks first.");
            }
            for (var tasks : groups.values()) {
                for (int i = 0; i < tasks.size(); i++)
                    tasks.get(i).setDurationMinutes(minutes / tasks.size() + (i < minutes % tasks.size() ? 1 : 0));
            }
            draft.setAvailableHoursPerDay(limit);
        }
        if (off != null) {
            DayOfWeek excluded = off;
            draft.setDays(draft.getDays().stream().filter(d -> d.getDate().getDayOfWeek() != excluded).toList());
        }
        String summary = limit == null ? "" : "Set " + limit + " hours total per study day, shared across its tasks. ";
        if (off != null) summary += "Removed tasks on " + off.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH) + "s from this draft.";
        return new PlannerChatResponse(draft, summary.trim());
    }
}
