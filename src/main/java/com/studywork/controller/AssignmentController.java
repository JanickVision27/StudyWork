package com.studywork.controller;

import com.studywork.dto.request.CreateAssignmentRequest;
import com.studywork.dto.request.UpdateAssignmentRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.AssignmentResponse;
import com.studywork.dto.response.AssignmentSummaryResponse;
import com.studywork.dto.response.PageResponse;
import com.studywork.service.AssignmentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Assignment management API (STEP 11): CRUD, publish, archive with
 * role-specific visibility and pagination.
 *
 * <p>{@code page}/{@code size} query params drive pagination (defaults
 * 0/20, size capped at 100). Drafts are hidden from students (404 on
 * detail, filtered from every list).</p>
 */
@RestController
@RequestMapping("/api/v1/assignments")
public class AssignmentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AssignmentService assignmentService;

    public AssignmentController(AssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping("/classroom/{classroomId}")
    public ResponseEntity<ApiResponse<AssignmentResponse>> createAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID classroomId,
            @Valid @RequestBody CreateAssignmentRequest request) {
        AssignmentResponse data = assignmentService.createAssignment(
                principal.getUsername(), classroomId, request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Assignment created as draft", data));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AssignmentSummaryResponse>>> getAssignments(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResponse<AssignmentSummaryResponse> data = assignmentService.getAssignments(
                principal.getUsername(), pageable(page, size));
        return ResponseEntity.ok(ApiResponse.success("Assignments retrieved", data));
    }

    @GetMapping("/classroom/{classroomId}")
    public ResponseEntity<ApiResponse<PageResponse<AssignmentSummaryResponse>>> getClassroomAssignments(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID classroomId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResponse<AssignmentSummaryResponse> data =
                assignmentService.getClassroomAssignments(
                        principal.getUsername(), classroomId, pageable(page, size));
        return ResponseEntity.ok(
                ApiResponse.success("Classroom assignments retrieved", data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AssignmentResponse>> getAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.getAssignmentById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Assignment retrieved", data));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AssignmentResponse>> updateAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAssignmentRequest request) {
        AssignmentResponse data =
                assignmentService.updateAssignment(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Assignment updated", data));
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<ApiResponse<AssignmentResponse>> publishAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.publishAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Assignment published", data));
    }

    @PostMapping("/{id}/archive")
    public ResponseEntity<ApiResponse<AssignmentResponse>> archiveAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.archiveAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Assignment archived", data));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<AssignmentResponse>> deleteAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.deleteAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success(
                "ARCHIVED".equals(data.getStatus())
                        ? "Submissions exist — assignment archived instead of delete"
                        : "Assignment deleted", data));
    }

    private Pageable pageable(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
