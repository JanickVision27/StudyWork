package com.studywork.dto.response;

import com.studywork.entity.AssignmentAttachment;

import java.time.LocalDateTime;
import java.util.UUID;

/** Assignment attachment reference (file stored externally, URL only). */
public class AttachmentResponse {

    private UUID id;
    private String fileName;
    private String fileUrl;
    private String contentType;
    private LocalDateTime createdAt;

    public AttachmentResponse() {
    }

    /** Maps an {@link AssignmentAttachment} to its DTO (DTO-only policy). */
    public static AttachmentResponse from(AssignmentAttachment attachment) {
        AttachmentResponse dto = new AttachmentResponse();
        dto.id = attachment.getId();
        dto.fileName = attachment.getFileName();
        dto.fileUrl = attachment.getFileUrl();
        dto.contentType = attachment.getContentType();
        dto.createdAt = attachment.getCreatedAt();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public void setFileUrl(String fileUrl) {
        this.fileUrl = fileUrl;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
