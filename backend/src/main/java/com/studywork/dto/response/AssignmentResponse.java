package com.studywork.dto.response;

import com.studywork.entity.Assignment;
import com.studywork.entity.AssignmentAttachment;
import com.studywork.enums.SubmissionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Full assignment representation (detail view). */
public class AssignmentResponse {

    private UUID id;
    private UUID classroomId;
    private String teacherName;
    private String title;
    private String description;
    private String instructions;
    private BigDecimal totalMarks;
    private LocalDateTime dueDate;
    private String status;
    private SubmissionType submissionType;
    private List<AttachmentResponse> attachments;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public AssignmentResponse() {
    }

    /**
     * Maps an {@link Assignment} to its DTO; attachments are provided by the
     * caller (loaded inside the service transaction).
     */
    public static AssignmentResponse from(Assignment assignment,
                                         List<AssignmentAttachment> attachmentEntities) {
        AssignmentResponse dto = new AssignmentResponse();
        dto.id = assignment.getId();
        if (assignment.getClassroom() != null) {
            dto.classroomId = assignment.getClassroom().getId();
        }
        dto.teacherName = assignment.getTeacher() != null
                ? assignment.getTeacher().getFullName() : null;
        dto.title = assignment.getTitle();
        dto.description = assignment.getDescription();
        dto.instructions = assignment.getInstructions();
        dto.totalMarks = assignment.getTotalMarks();
        dto.dueDate = assignment.getDueDate();
        dto.status = assignment.getStatus() != null ? assignment.getStatus().name() : null;
        dto.submissionType = assignment.getSubmissionType();
        dto.attachments = attachmentEntities == null ? null
                : attachmentEntities.stream().map(AttachmentResponse::from).toList();
        dto.createdAt = assignment.getCreatedAt();
        dto.updatedAt = assignment.getUpdatedAt();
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

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
    public SubmissionType getSubmissionType() { return submissionType; }
    public void setSubmissionType(SubmissionType submissionType) { this.submissionType = submissionType; }

    public List<AttachmentResponse> getAttachments() {
        return attachments;
    }

    public void setAttachments(List<AttachmentResponse> attachments) {
        this.attachments = attachments;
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
