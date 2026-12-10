package com.studywork.controller;

import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.StudentDashboardResponse;
import com.studywork.dto.response.TeacherDashboardResponse;
import com.studywork.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

 *
 * <p><b>Access rules (STEP 20)</b> — enforced in {@code DashboardService}:
 * <ul>
 *   <li>{@code GET /student} — role <b>STUDENT</b> only (teacher → 403,
 *       anonymous → 401); data is scoped to the caller's own
 *       memberships/submissions/tasks.</li>
 *   <li>{@code GET /teacher} — role <b>TEACHER</b> only (student → 403);
 *       data is scoped to classrooms the caller owns.</li>
 * </ul>
 */
@Tag(name = "Dashboard")
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "Student dashboard statistics", description = "STUDENT only; computed from PostgreSQL (no AI).")
    @GetMapping("/student")
    public ResponseEntity<ApiResponse<StudentDashboardResponse>> studentDashboard(
            @AuthenticationPrincipal UserDetails principal) {
        StudentDashboardResponse data =
                dashboardService.getStudentDashboard(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Student dashboard retrieved", data));
    }

    @Operation(summary = "Teacher dashboard statistics", description = "TEACHER only; scoped to owned classrooms.")
    @GetMapping("/teacher")
    public ResponseEntity<ApiResponse<TeacherDashboardResponse>> teacherDashboard(
            @AuthenticationPrincipal UserDetails principal) {
        TeacherDashboardResponse data =
                dashboardService.getTeacherDashboard(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Teacher dashboard retrieved", data));
    }
}
