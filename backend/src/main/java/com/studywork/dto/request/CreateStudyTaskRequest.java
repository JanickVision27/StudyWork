package com.studywork.dto.request;

import com.studywork.enums.StudyTaskPriority;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * POST /api/v1/study-tasks payload (STUDENT only).
 * {@code assignmentId} is optional — when present the student must be
 * enrolled in that assignment's classroom (checked in the service).
 */
public class CreateStudyTaskRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 255, message = "Title must be at most 255 characters")
    private String title;

    private String description;

    /** Optional; defaults to MEDIUM when omitted (documented). */
    private StudyTaskPriority priority;

    private LocalDateTime dueDate;

    @NotNull(message = "Estimated hours are required")
    @DecimalMin(value = "0.01", message = "Estimated hours must be greater than 0")
    private BigDecimal estimatedHours;

    private UUID assignmentId;

    public CreateStudyTaskRequest() {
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

    public UUID getAssignmentId() {
        return assignmentId;
    }

    public void setAssignmentId(UUID assignmentId) {
        this.assignmentId = assignmentId;
    }
}
