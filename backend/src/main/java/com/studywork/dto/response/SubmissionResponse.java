package com.studywork.dto.response;

import com.studywork.entity.Submission;
import com.studywork.entity.SubmissionAttempt;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Submission with its latest attempt and total attempt count (attempt
 * history itself is served by the attempts endpoint).
 */
public class SubmissionResponse {

    private UUID id;
    private UUID assignmentId;
    private UUID studentId;
    private String studentName;
    private String status;
    private LocalDateTime submittedAt;
    private SubmissionAttemptResponse latestAttempt;
    private int attempts;
    private String fileUrl;
    private String fileName;
    private Long fileSize;

    public SubmissionResponse() {
    }

    /**
     * Maps a {@link Submission} to its DTO; the attempt list (LAZY) must be
     * provided by the caller inside a transaction, ordered by attempt number.
     */
    public static SubmissionResponse from(Submission submission,
                                          List<SubmissionAttempt> orderedAttempts) {
        SubmissionResponse dto = new SubmissionResponse();
        dto.id = submission.getId();
        if (submission.getAssignment() != null) {
            dto.assignmentId = submission.getAssignment().getId();
        }
        if (submission.getStudent() != null) {
            dto.studentId = submission.getStudent().getId();
            dto.studentName = submission.getStudent().getFullName();
        }
        dto.status = submission.getStatus() != null ? submission.getStatus().name() : null;
        dto.submittedAt = submission.getSubmittedAt();
        dto.fileUrl = submission.getFileUrl();
        dto.fileName = submission.getFileName();
        dto.fileSize = submission.getFileSize();
        dto.attempts = orderedAttempts == null ? 0 : orderedAttempts.size();
        if (orderedAttempts != null && !orderedAttempts.isEmpty()) {
            dto.latestAttempt = SubmissionAttemptResponse.from(
                    orderedAttempts.get(orderedAttempts.size() - 1));
        }
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getAssignmentId() {
        return assignmentId;
    }

    public void setAssignmentId(UUID assignmentId) {
        this.assignmentId = assignmentId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public void setStudentId(UUID studentId) {
        this.studentId = studentId;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public SubmissionAttemptResponse getLatestAttempt() {
        return latestAttempt;
    }

    public void setLatestAttempt(SubmissionAttemptResponse latestAttempt) {
        this.latestAttempt = latestAttempt;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
    }
    public String getFileUrl() { return fileUrl; }
    public void setFileUrl(String fileUrl) { this.fileUrl = fileUrl; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public Long getFileSize() { return fileSize; }
    public void setFileSize(Long fileSize) { this.fileSize = fileSize; }
}
