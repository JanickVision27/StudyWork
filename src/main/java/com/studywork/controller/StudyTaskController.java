package com.studywork.controller;

import com.studywork.dto.request.CreateStudyTaskRequest;
import com.studywork.dto.request.UpdateStudyTaskRequest;
import com.studywork.dto.request.UpdateStudyTaskStatusRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.PageResponse;
import com.studywork.dto.response.StudyTaskResponse;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.service.StudyTaskService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Student study-task API (STEP 14): CRUD, status transitions, filtering,
 * pagination and the upcoming-tasks view. Every endpoint is scoped to the
 * authenticated student — foreign tasks return 404.
 */
@RestController
@RequestMapping("/api/v1/study-tasks")
public class StudyTaskController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StudyTaskService studyTaskService;

    public StudyTaskController(StudyTaskService studyTaskService) {
        this.studyTaskService = studyTaskService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<StudyTaskResponse>> createTask(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody CreateStudyTaskRequest request) {
        StudyTaskResponse data =
                studyTaskService.createTask(principal.getUsername(), request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Task created", data));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<StudyTaskResponse>>> getTasks(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(required = false) StudyTaskStatus status,
            @RequestParam(required = false) StudyTaskPriority priority,
            @RequestParam(required = false) LocalDateTime dueFrom,
            @RequestParam(required = false) LocalDateTime dueTo,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResponse<StudyTaskResponse> data = studyTaskService.getTasks(
                principal.getUsername(), status, priority, dueFrom, dueTo, sort,
                pageable(page, size));
        return ResponseEntity.ok(ApiResponse.success("Tasks retrieved", data));
    }

    @GetMapping("/upcoming")
    public ResponseEntity<ApiResponse<PageResponse<StudyTaskResponse>>> getUpcoming(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResponse<StudyTaskResponse> data =
                studyTaskService.getUpcomingTasks(principal.getUsername(),
                        pageable(page, size));
        return ResponseEntity.ok(ApiResponse.success("Upcoming tasks retrieved", data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<StudyTaskResponse>> getTask(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        StudyTaskResponse data =
                studyTaskService.getTaskById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Task retrieved", data));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<StudyTaskResponse>> updateTask(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateStudyTaskRequest request) {
        StudyTaskResponse data =
                studyTaskService.updateTask(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Task updated", data));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<ApiResponse<StudyTaskResponse>> updateStatus(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateStudyTaskStatusRequest request) {
        StudyTaskResponse data = studyTaskService.updateTaskStatus(
                principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Task status updated", data));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTask(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        studyTaskService.deleteTask(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Task deleted", null));
    }

    private Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(0, page),
                Math.min(Math.max(1, size), MAX_PAGE_SIZE));
    }
}
