package com.studywork.dto.response;

import com.studywork.enums.ReminderType;
import com.studywork.entity.StudyPlanItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One scheduled item of a study plan. */
public class StudyPlanItemResponse {
    private ReminderType reminderType;
    public ReminderType getReminderType() { return reminderType; }

    private UUID taskId;
    private String taskTitle;
    private LocalDate scheduledDate;
    private BigDecimal allocatedHours;
    private String aiReason;

    public StudyPlanItemResponse() {
    }

    /** Maps a {@link StudyPlanItem} to its DTO (task title resolved). */
    public static StudyPlanItemResponse from(StudyPlanItem item) {
        StudyPlanItemResponse dto = new StudyPlanItemResponse();
        if (item.getStudyTask() != null) {
            dto.reminderType = item.getStudyTask().getReminderType();
            dto.taskId = item.getStudyTask().getId();
            dto.taskTitle = item.getStudyTask().getTitle();
        }
        dto.scheduledDate = item.getScheduledDate();
        dto.allocatedHours = item.getAllocatedHours();
        dto.aiReason = item.getAiReason();
        return dto;
    }

    public UUID getTaskId() {
        return taskId;
    }

    public void setTaskId(UUID taskId) {
        this.taskId = taskId;
    }

    public String getTaskTitle() {
        return taskTitle;
    }

    public void setTaskTitle(String taskTitle) {
        this.taskTitle = taskTitle;
    }

    public LocalDate getScheduledDate() {
        return scheduledDate;
    }

    public void setScheduledDate(LocalDate scheduledDate) {
        this.scheduledDate = scheduledDate;
    }

    public BigDecimal getAllocatedHours() {
        return allocatedHours;
    }

    public void setAllocatedHours(BigDecimal allocatedHours) {
        this.allocatedHours = allocatedHours;
    }

    public String getAiReason() {
        return aiReason;
    }

    public void setAiReason(String aiReason) {
        this.aiReason = aiReason;
    }
}
