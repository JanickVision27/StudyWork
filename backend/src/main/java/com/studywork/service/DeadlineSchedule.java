package com.studywork.service;

import com.studywork.dto.response.PlannerChatResponse;
import com.studywork.dto.response.PlannerDraft;
import com.studywork.dto.response.PlannerDraft.PlannerDay;
import com.studywork.dto.response.PlannerDraft.PlannerTask;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.exception.BadRequestException;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Explicit multi-deadline rebuilds need not fit the original single-assignment window. */
final class DeadlineSchedule {
    private static final Pattern DUE = Pattern.compile(
            "(?:^|[.:,;]\\s*|\\band\\s+)(?:and\\s+)?(?:my\\s+)?([^.,;:\\n]{1,180}?)\\s+(?:is\\s+)?due\\s+(?:on\\s+)?(\\d{1,2} [a-z]+ \\d{4})",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HOURS = Pattern.compile("\\b(\\d+(?:\\.\\d+)?)\\s*hours? (?:per day|a day|daily)", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DATE = new DateTimeFormatterBuilder().parseCaseInsensitive()
            .appendPattern("d MMMM uuuu").toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    private record Work(String title, LocalDate due) {}

    static PlannerChatResponse build(PlannerDraft original, String prompt) {
        String lower = prompt.toLowerCase(Locale.ENGLISH);
        if (!lower.contains("monday to saturday") || !lower.contains("plan")) return null;
        var hours = HOURS.matcher(prompt);
        if (!hours.find()) return null;
        var matcher = DUE.matcher(prompt);
        List<Work> work = new ArrayList<>();
        while (matcher.find()) {
            try {
                work.add(new Work(matcher.group(1).trim(), LocalDate.parse(matcher.group(2), DATE)));
            } catch (DateTimeParseException invalid) {
                throw new BadRequestException("Check the deadline: " + matcher.group(2));
            }
        }
        if (work.size() != 2) return null;
        work.sort(Comparator.comparing(Work::due));
        BigDecimal budget = new BigDecimal(hours.group(1));
        if (budget.compareTo(new BigDecimal("0.5")) < 0 || budget.compareTo(BigDecimal.valueOf(24)) > 0)
            throw new BadRequestException("Choose between 0.5 and 24 study hours per day.");
        int minutes = budget.multiply(BigDecimal.valueOf(60)).intValue();
        LocalDate start = original.getStartDate();
        LocalDate end = work.getLast().due();
        if (!start.isBefore(work.getFirst().due()) || end.isAfter(start.plusYears(1)))
            throw new BadRequestException("Choose a start before the first deadline and deadlines within one year.");

        // Reserve the day before each deadline for final checks. Share overlapping
        // days 60/40, giving the earlier assignment the first session each day.
        var days = new TreeMap<LocalDate, PlannerDay>();
        for (Work item : work) {
            var dates = start.datesUntil(item.due()).filter(d -> d.getDayOfWeek() != DayOfWeek.SUNDAY).toList();
            if (dates.size() < 2) throw new BadRequestException("Start earlier to allow time for drafting and review.");
            for (int i = 0; i < dates.size(); i++) {
                LocalDate date = dates.get(i);
                PlannerDay day = days.computeIfAbsent(date, d -> {
                    PlannerDay created = new PlannerDay();
                    created.setDate(d);
                    return created;
                });
                boolean first = item == work.getFirst();
                int early = Math.min(minutes - 15, minutes * 3 / 5);
                int duration = date.isBefore(work.getFirst().due()) ? (first ? early : minutes - early) : minutes;
                PlannerTask task = new PlannerTask();
                boolean review = i == dates.size() - 1;
                String phase = review ? "Review and finalize" : i == 0 ? "Research and outline"
                        : i == dates.size() - 2 ? "Revise the draft" : "Draft section " + i;
                task.setTitle(phase + ": " + item.title());
                task.setDescription(phase + " for " + item.title() + ". Deadline: " + item.due() + ".");
                task.setPriority(first || review ? StudyTaskPriority.HIGH : StudyTaskPriority.MEDIUM);
                task.setDurationMinutes(Math.min(240, duration));
                task.setGuideSteps(review ? List.of("Check the rubric and references.", "Proofread and export the final copy.", "Submit and verify receipt.")
                        : i == 0 ? List.of("Identify the required deliverables.", "Collect reliable sources.", "Outline the sections and key claims.")
                        : List.of("Review the outline and previous notes.", "Develop the next section with evidence.", "Check the draft and flag remaining gaps."));
                day.getTasks().add(task);
            }
        }
        PlannerDraft result = new PlannerDraft();
        result.setAssignmentTitle(work.getFirst().title() + " & " + work.getLast().title());
        result.setStartDate(start);
        result.setEndDate(end);
        result.setAvailableHoursPerDay(budget);
        result.setDays(new ArrayList<>(days.values()));
        return new PlannerChatResponse(result, "Rebuilt as a self-study plan for both deadlines using your schedule. "
                + "Sundays are free, with final review before each deadline.");
    }
}
