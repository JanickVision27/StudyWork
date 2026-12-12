package com.studywork.dto.response;

import com.studywork.entity.SubmissionAttempt;

import java.time.LocalDateTime;
import java.util.UUID;

/** One submission attempt (immutable history entry). */
public class SubmissionAttemptResponse {

    private UUID id;
    private Integer attemptNumber;
    private String textResponse;
    private String fileUrl;
    private String fileName;
    private Long fileSize;
    private String externalLink;
    private LocalDateTime submittedAt;

    public SubmissionAttemptResponse() {
    }

    /** Maps a {@link SubmissionAttempt} to its DTO (DTO-only policy). */
    public static SubmissionAttemptResponse from(SubmissionAttempt attempt) {
        SubmissionAttemptResponse dto = new SubmissionAttemptResponse();
        dto.id = attempt.getId();
        dto.attemptNumber = attempt.getAttemptNumber();
        dto.textResponse = attempt.getTextResponse();
        dto.fileUrl = attempt.getFileUrl();
        dto.fileName = attempt.getFileName();
        dto.fileSize = attempt.getFileSize();
        dto.externalLink = attempt.getExternalLink();
        dto.submittedAt = attempt.getSubmittedAt();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Integer getAttemptNumber() {
        return attemptNumber;
    }

    public void setAttemptNumber(Integer attemptNumber) {
        this.attemptNumber = attemptNumber;
    }

    public String getTextResponse() {
        return textResponse;
    }

    public void setTextResponse(String textResponse) {
        this.textResponse = textResponse;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public void setFileUrl(String fileUrl) {
        this.fileUrl = fileUrl;
    }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public Long getFileSize() { return fileSize; }
    public void setFileSize(Long fileSize) { this.fileSize = fileSize; }

    public String getExternalLink() {
        return externalLink;
    }

    public void setExternalLink(String externalLink) {
        this.externalLink = externalLink;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }
}
