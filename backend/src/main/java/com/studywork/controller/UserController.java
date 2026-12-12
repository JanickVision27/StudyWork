package com.studywork.controller;

import com.studywork.dto.request.ReminderPreferenceRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.AvatarResponse;
import com.studywork.dto.response.ReminderPreferenceResponse;
import com.studywork.dto.response.UserResponse;
import com.studywork.service.UserSettingsService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserSettingsService settings;
    public UserController(UserSettingsService settings) { this.settings = settings; }

    @PostMapping(value = "/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AvatarResponse>> uploadAvatar(@AuthenticationPrincipal UserDetails user,
            @RequestPart("file") MultipartFile file) {
        UserResponse saved = settings.uploadAvatar(user.getUsername(), file);
        return ResponseEntity.ok(ApiResponse.success("Avatar uploaded", new AvatarResponse(saved.getProfileImageUrl())));
    }

    @DeleteMapping("/profile/avatar")
    public ResponseEntity<ApiResponse<AvatarResponse>> deleteAvatar(@AuthenticationPrincipal UserDetails user) {
        settings.removeAvatar(user.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Avatar removed", new AvatarResponse(null)));
    }

    @GetMapping("/reminder-preference")
    public ResponseEntity<ApiResponse<ReminderPreferenceResponse>> getReminder(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Reminder preference retrieved",
                new ReminderPreferenceResponse(settings.getReminderPreference(user.getUsername()))));
    }

    @PutMapping("/reminder-preference")
    public ResponseEntity<ApiResponse<ReminderPreferenceResponse>> setReminder(@AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody ReminderPreferenceRequest request) {
        int days = settings.setReminderPreference(user.getUsername(), request.getDaysBefore());
        return ResponseEntity.ok(ApiResponse.success("Reminder preference updated", new ReminderPreferenceResponse(days)));
    }
}
