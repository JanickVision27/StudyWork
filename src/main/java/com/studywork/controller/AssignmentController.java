package com.studywork.controller;

import com.studywork.dto.request.CreateAssignmentRequest;
import com.studywork.dto.request.UpdateAssignmentRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.AssignmentResponse;
import com.studywork.dto.response.AssignmentSummaryResponse;
import com.studywork.dto.response.PageResponse;
import com.studywork.service.AssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

 *
 * <p><b>Access rules (STEP 20)</b> — enforced in {@code AssignmentService}:
 * <ul>
 *   <li>{@code POST /classroom/{classroomId}} — JWT + role <b>TEACHER</b>
 *       who <b>owns</b> that classroom (other teachers → 403).</li>
 *   <li>{@code GET /} — STUDENT: <b>PUBLISHED</b> assignments of enrolled
 *       classrooms only; TEACHER: assignments of own classrooms.</li>
 *   <li>{@code GET /classroom/{classroomId}} — owner teacher or enrolled
 *       student (403 otherwise).</li>
 *   <li>{@code GET /{id}} — owner teacher; enrolled student only when
 *       <b>PUBLISHED</b> (drafts → 404 so students cannot probe existence).</li>
 *   <li>{@code PUT /{id}}, {@code POST /{id}/publish},
 *       {@code POST /{id}/archive}, {@code DELETE /{id}} — <b>owning teacher
 *       only</b> (other teachers → 403, students → 403).</li>
 * </ul>
 */
@Tag(name = "Assignment")
@RestController
@RequestMapping("/api/v1/assignments")
public class AssignmentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AssignmentService assignmentService;

    public AssignmentController(AssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @Operation(summary = "Create an assignment (draft)", description = "TEACHER who owns the classroom; totalMarks > 0 and future dueDate.")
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

    @Operation(summary = "List assignments (paginated)", description = "STUDENT: PUBLISHED in enrolled classrooms. TEACHER: own assignments.")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AssignmentSummaryResponse>>> getAssignments(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResponse<AssignmentSummaryResponse> data = assignmentService.getAssignments(
                principal.getUsername(), pageable(page, size));
        return ResponseEntity.ok(ApiResponse.success("Assignments retrieved", data));
    }

    @Operation(summary = "List a classroom's assignments", description = "Owner teacher or enrolled student; students never see DRAFTs.")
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

    @Operation(summary = "Get an assignment by id", description = "Owner teacher; enrolled student only when PUBLISHED (draft → 404).")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AssignmentResponse>> getAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.getAssignmentById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Assignment retrieved", data));
    }

    @Operation(summary = "Update an assignment", description = "Owner teacher only; submissions are never modified.")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AssignmentResponse>> updateAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAssignmentRequest request) {
        AssignmentResponse data =
                assignmentService.updateAssignment(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Assignment updated", data));
    }

    @Operation(summary = "Publish a draft assignment", description = "Owner teacher only; DRAFT → PUBLISHED.")
    @PostMapping("/{id}/publish")
    public ResponseEntity<ApiResponse<AssignmentResponse>> publishAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.publishAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Assignment published", data));
    }

    @Operation(summary = "Archive an assignment", description = "Owner teacher only; stops accepting submissions.")
    @PostMapping("/{id}/archive")
    public ResponseEntity<ApiResponse<AssignmentResponse>> archiveAssignment(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentResponse data =
                assignmentService.archiveAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Assignment archived", data));
    }

    @Operation(summary = "Delete an assignment", description = "Owner teacher only; archived instead when submissions exist.")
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
