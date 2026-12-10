package com.studywork.dto.response;

import com.studywork.entity.Feedback;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Teacher feedback for a submission (marks + comments). */
public class FeedbackResponse {

    private UUID id;
    private UUID submissionId;
    private String teacherName;
    private BigDecimal marksAwarded;
    private String comments;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public FeedbackResponse() {
    }

    /** Maps a {@link Feedback} to its DTO (DTO-only policy). */
    public static FeedbackResponse from(Feedback feedback) {
        FeedbackResponse dto = new FeedbackResponse();
        dto.id = feedback.getId();
        if (feedback.getSubmission() != null) {
            dto.submissionId = feedback.getSubmission().getId();
        }
        dto.teacherName = feedback.getTeacher() != null
                ? feedback.getTeacher().getFullName() : null;
        dto.marksAwarded = feedback.getMarksAwarded();
        dto.comments = feedback.getComments();
        dto.createdAt = feedback.getCreatedAt();
        dto.updatedAt = feedback.getUpdatedAt();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(UUID submissionId) {
        this.submissionId = submissionId;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
    }

    public BigDecimal getMarksAwarded() {
        return marksAwarded;
    }

    public void setMarksAwarded(BigDecimal marksAwarded) {
        this.marksAwarded = marksAwarded;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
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
