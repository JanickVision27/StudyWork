package com.studywork.dto.request;

import com.studywork.enums.ReminderType;
import com.studywork.enums.StudyTaskPriority;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * PUT /api/v1/study-tasks/{id} payload — all fields optional; only provided
 * fields are applied. Never modifies the linked assignment (the DTO has no
 * assignmentId by design).
 */
public class UpdateStudyTaskRequest {
    private ReminderType reminderType;
    public void setReminderType(ReminderType value) { reminderType = value; }
    public ReminderType getReminderType() { return reminderType; }

    @Size(max = 255, message = "Title must be at most 255 characters")
    private String title;

    private String description;

    private StudyTaskPriority priority;

    private LocalDateTime dueDate;

    @DecimalMin(value = "0.01", message = "Estimated hours must be greater than 0")
    private BigDecimal estimatedHours;

    public UpdateStudyTaskRequest() {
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

    public StudyTaskPriority getPriority() {
        return priority;
    }

    public void setPriority(StudyTaskPriority priority) {
        this.priority = priority;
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
}
