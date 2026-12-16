package com.studywork.dto.response;

import com.studywork.enums.ReminderType;
import com.studywork.entity.StudyTask;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Study task representation (never exposes other students' data). */
public class StudyTaskResponse {
    private ReminderType reminderType;
    public ReminderType getReminderType() { return reminderType; }

    private UUID id;
    private String title;
    private String description;
    private String priority;
    private String status;
    private LocalDateTime dueDate;
    private BigDecimal estimatedHours;
    /** Null for personal tasks not linked to an assignment. */
    private String assignmentTitle;
    /**
     * AI execution guide for this subtask (3-4 numbered steps), stored
     * newline-separated on the entity and exposed as an array. Null for
     * tasks that were created manually or before V19.
     */
    private List<String> guideSteps;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public StudyTaskResponse() {
    }

    /** Maps a {@link StudyTask} to its DTO (DTO-only policy). */
    public static StudyTaskResponse from(StudyTask task) {
        StudyTaskResponse dto = new StudyTaskResponse();
        dto.reminderType = task.getReminderType();
        dto.id = task.getId();
        dto.title = task.getTitle();
        dto.description = task.getDescription();
        dto.priority = task.getPriority() != null ? task.getPriority().name() : null;
        dto.status = task.getStatus() != null ? task.getStatus().name() : null;
        dto.dueDate = task.getDueDate();
        dto.estimatedHours = task.getEstimatedHours();
        if (task.getAssignment() != null) {
            dto.assignmentTitle = task.getAssignment().getTitle();
        }
        if (task.getGuideSteps() != null && !task.getGuideSteps().isBlank()) {
            dto.guideSteps = Arrays.stream(task.getGuideSteps().split("\n"))
                    .map(String::trim)
                    .filter(step -> !step.isEmpty())
                    .toList();
        }
        dto.createdAt = task.getCreatedAt();
        dto.updatedAt = task.getUpdatedAt();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }

    public BigDecimal getEstimatedHours() {
        return estimatedHours;
    }

    public void setEstimatedHours(BigDecimal estimatedHours) {
        this.estimatedHours = estimatedHours;
    }

    public String getAssignmentTitle() {
        return assignmentTitle;
    }

    public void setAssignmentTitle(String assignmentTitle) {
        this.assignmentTitle = assignmentTitle;
    }

    public List<String> getGuideSteps() {
        return guideSteps;
    }

    public void setGuideSteps(List<String> guideSteps) {
        this.guideSteps = guideSteps;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
