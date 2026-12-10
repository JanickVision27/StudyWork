package com.studywork.dto.response;

import com.studywork.entity.Assignment;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Lightweight assignment representation for list endpoints. */
public class AssignmentSummaryResponse {

    private UUID id;
    private UUID classroomId;
    private String title;
    private BigDecimal totalMarks;
    private LocalDateTime dueDate;
    private String status;
    private LocalDateTime createdAt;

    public AssignmentSummaryResponse() {
    }

    /** Maps an {@link Assignment} to its summary DTO (DTO-only policy). */
    public static AssignmentSummaryResponse from(Assignment assignment) {
        AssignmentSummaryResponse dto = new AssignmentSummaryResponse();
        dto.id = assignment.getId();
        if (assignment.getClassroom() != null) {
            dto.classroomId = assignment.getClassroom().getId();
        }
        dto.title = assignment.getTitle();
        dto.totalMarks = assignment.getTotalMarks();
        dto.dueDate = assignment.getDueDate();
        dto.status = assignment.getStatus() != null ? assignment.getStatus().name() : null;
        dto.createdAt = assignment.getCreatedAt();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getClassroomId() {
        return classroomId;
    }

    public void setClassroomId(UUID classroomId) {
        this.classroomId = classroomId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
