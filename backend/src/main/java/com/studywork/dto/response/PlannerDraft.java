package com.studywork.dto.response;
import com.studywork.enums.ReminderType;

import com.studywork.enums.StudyTaskPriority;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PlannerDraft {
    private ReminderType reminderType = ReminderType.NONE;
    public ReminderType getReminderType() { return reminderType; }
    public void setReminderType(ReminderType value) { reminderType = value == null ? ReminderType.NONE : value; }

    private UUID assignmentId;
    private String assignmentTitle;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal availableHoursPerDay;
    private List<PlannerDay> days = new ArrayList<>();
    public UUID getAssignmentId() { return assignmentId; }
    public void setAssignmentId(UUID assignmentId) { this.assignmentId = assignmentId; }
    public String getAssignmentTitle() { return assignmentTitle; }
    public void setAssignmentTitle(String assignmentTitle) { this.assignmentTitle = assignmentTitle; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public BigDecimal getAvailableHoursPerDay() { return availableHoursPerDay; }
    public void setAvailableHoursPerDay(BigDecimal availableHoursPerDay) { this.availableHoursPerDay = availableHoursPerDay; }
    public List<PlannerDay> getDays() { return days; }
    public void setDays(List<PlannerDay> days) { this.days = days == null ? new ArrayList<>() : days; }

    public static class PlannerDay {
        private LocalDate date;
        private List<PlannerTask> tasks = new ArrayList<>();
        public LocalDate getDate() { return date; }
        public void setDate(LocalDate date) { this.date = date; }
        public List<PlannerTask> getTasks() { return tasks; }
        public void setTasks(List<PlannerTask> tasks) { this.tasks = tasks == null ? new ArrayList<>() : tasks; }
    }

    public static class PlannerTask {
        private ReminderType reminderType;
        public ReminderType getReminderType() { return reminderType; }
        public void setReminderType(ReminderType value) { reminderType = value; }
        private String title;
        private String description;
        private StudyTaskPriority priority = StudyTaskPriority.MEDIUM;
        private Integer durationMinutes = 60;
        /** 3-4 numbered instructions telling the student how to execute this exact task. */
        private List<String> guideSteps = new ArrayList<>();
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public StudyTaskPriority getPriority() { return priority; }
        public void setPriority(StudyTaskPriority priority) { this.priority = priority; }
        public Integer getDurationMinutes() { return durationMinutes; }
        public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }
        public List<String> getGuideSteps() { return guideSteps; }
        public void setGuideSteps(List<String> guideSteps) {
            this.guideSteps = guideSteps == null ? new ArrayList<>() : guideSteps;
        }
    }
}
