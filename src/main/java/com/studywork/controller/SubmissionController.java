package com.studywork.controller;

import com.studywork.dto.request.CreateSubmissionRequest;
import com.studywork.dto.request.ResubmitRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.SubmissionAttemptResponse;
import com.studywork.dto.response.SubmissionResponse;
import com.studywork.service.SubmissionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Submission workflow API (STEP 12): first submission (attempt #1),
 * resubmission (attempt #N+1), reads for owner/classroom teacher, and the
 * teacher's per-assignment submission list.
 */
@RestController
@RequestMapping("/api/v1/submissions")
public class SubmissionController {

    private final SubmissionService submissionService;

    public SubmissionController(SubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping("/assignment/{assignmentId}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> submit(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID assignmentId,
            @Valid @RequestBody CreateSubmissionRequest request) {
        SubmissionResponse data = submissionService.submitAssignment(
                principal.getUsername(), assignmentId, request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Submission recorded", data));
    }

    @PostMapping("/{id}/resubmit")
    public ResponseEntity<ApiResponse<SubmissionResponse>> resubmit(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody ResubmitRequest request) {
        SubmissionResponse data =
                submissionService.resubmit(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Resubmission recorded", data));
    }

    @GetMapping("/my/assignment/{assignmentId}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> getMySubmission(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID assignmentId) {
        SubmissionResponse data = submissionService.getMySubmission(
                principal.getUsername(), assignmentId);
        return ResponseEntity.ok(ApiResponse.success("Submission retrieved", data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> getSubmission(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        SubmissionResponse data =
                submissionService.getSubmissionById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Submission retrieved", data));
    }

    @GetMapping("/{id}/attempts")
    public ResponseEntity<ApiResponse<List<SubmissionAttemptResponse>>> getAttempts(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        List<SubmissionAttemptResponse> data =
                submissionService.getSubmissionAttempts(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Attempts retrieved", data));
    }

    @GetMapping("/assignment/{assignmentId}")
    public ResponseEntity<ApiResponse<List<SubmissionResponse>>> getAssignmentSubmissions(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID assignmentId) {
        List<SubmissionResponse> data = submissionService.getAssignmentSubmissions(
                principal.getUsername(), assignmentId);
        return ResponseEntity.ok(ApiResponse.success("Submissions retrieved", data));
    }
}
