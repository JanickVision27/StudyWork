package com.studywork.controller;

import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.StudentDashboardResponse;
import com.studywork.dto.response.TeacherDashboardResponse;
import com.studywork.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard API (STEP 15): role-scoped statistics computed from the
 * database. Students hit {@code /dashboard/student}, teachers
 * {@code /dashboard/teacher} — the wrong role gets 403.
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/student")
    public ResponseEntity<ApiResponse<StudentDashboardResponse>> studentDashboard(
            @AuthenticationPrincipal UserDetails principal) {
        StudentDashboardResponse data =
                dashboardService.getStudentDashboard(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Student dashboard retrieved", data));
    }

    @GetMapping("/teacher")
    public ResponseEntity<ApiResponse<TeacherDashboardResponse>> teacherDashboard(
            @AuthenticationPrincipal UserDetails principal) {
        TeacherDashboardResponse data =
                dashboardService.getTeacherDashboard(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Teacher dashboard retrieved", data));
    }
}
