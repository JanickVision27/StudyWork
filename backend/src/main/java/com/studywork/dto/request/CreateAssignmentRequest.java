package com.studywork.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.studywork.enums.SubmissionType;

/**
 * POST /api/v1/assignments payload (TEACHER owning the classroom).
 * totalMarks must be > 0 and dueDate in the future — enforced in
 * {@code AssignmentService} for precise error messages.
 */
public class CreateAssignmentRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 255, message = "Title must be at most 255 characters")
    private String title;

    private String description;

    private String instructions;

    @NotNull(message = "Total marks are required")
    private BigDecimal totalMarks;

    @NotNull(message = "Due date is required")
    private LocalDateTime dueDate;
    private SubmissionType submissionType = SubmissionType.TEXT;

    public CreateAssignmentRequest() {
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

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public BigDecimal getTotalMarks() {
        return totalMarks;
    }

    public void setTotalMarks(BigDecimal totalMarks) {
        this.totalMarks = totalMarks;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }
    public SubmissionType getSubmissionType() { return submissionType; }
    public void setSubmissionType(SubmissionType submissionType) { this.submissionType = submissionType; }
}
