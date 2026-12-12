package com.studywork.controller;

import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.NotificationResponse;
import com.studywork.dto.response.UnreadCountResponse;
import com.studywork.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * In-app notification bell API:
 *
 * <ul>
 *   <li>{@code GET /api/v1/notifications} — caller's notifications,
 *       newest first,</li>
 *   <li>{@code GET /api/v1/notifications/unread-count} — badge count,</li>
 *   <li>{@code PATCH /api/v1/notifications/{id}/read} — mark one as read,</li>
 *   <li>{@code PATCH /api/v1/notifications/read-all} — clear the badge.</li>
 * </ul>
 *
 * <p>Any authenticated user (student or teacher); every row is scoped to the
 * caller inside {@link NotificationService}.</p>
 */
@Tag(name = "Notification")
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "List my notifications", description = "Authenticated user; sorted created_at DESC.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<NotificationResponse>>> list(
            @AuthenticationPrincipal UserDetails principal) {
        List<NotificationResponse> data =
                notificationService.list(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Notifications retrieved", data));
    }

    @Operation(summary = "Unread notification count", description = "Drives the red badge on the bell icon.")
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> unreadCount(
            @AuthenticationPrincipal UserDetails principal) {
        UnreadCountResponse data =
                notificationService.unreadCount(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Unread count retrieved", data));
    }

    @Operation(summary = "Mark one notification as read", description = "Owner only; foreign ids → 404.")
    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markRead(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        NotificationResponse data =
                notificationService.markRead(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Notification marked as read", data));
    }

    @Operation(summary = "Mark all notifications as read", description = "Clears the caller's unread badge.")
    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<Void>> markAllRead(
            @AuthenticationPrincipal UserDetails principal) {
        notificationService.markAllRead(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("All notifications marked as read", null));
    }
}
