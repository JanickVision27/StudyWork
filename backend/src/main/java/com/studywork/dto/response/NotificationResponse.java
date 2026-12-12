package com.studywork.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.studywork.entity.Notification;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row of GET /api/v1/notifications (bell dropdown). */
public class NotificationResponse {

    private UUID id;
    private String title;
    private String message;
    private String type;
    private boolean isRead;
    private LocalDateTime createdAt;
    private String linkUrl;

    public NotificationResponse() {
    }

    /** Maps a {@link Notification} to its DTO (DTO-only policy). */
    public static NotificationResponse from(Notification notification) {
        NotificationResponse dto = new NotificationResponse();
        dto.id = notification.getId();
        dto.title = notification.getTitle();
        dto.message = notification.getMessage();
        dto.type = notification.getType();
        dto.isRead = notification.isRead();
        dto.createdAt = notification.getCreatedAt();
        dto.linkUrl = notification.getLinkUrl();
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

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    // `isRead()` would otherwise serialize as "read" (Jackson strips the
    // "is" prefix) — @JsonProperty pins the API field to `isRead`, exactly
    // like ClassroomResponse does for `isActive`.
    @JsonProperty("isRead")
    public boolean isRead() {
        return isRead;
    }

    @JsonProperty("isRead")
    public void setIsRead(boolean read) {
        isRead = read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getLinkUrl() {
        return linkUrl;
    }

    public void setLinkUrl(String linkUrl) {
        this.linkUrl = linkUrl;
    }
}
