package com.studywork.controller;

import com.studywork.dto.request.CreateFeedbackRequest;
import com.studywork.dto.request.UpdateFeedbackRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.FeedbackResponse;
import com.studywork.dto.response.GradingSummaryResponse;
import com.studywork.service.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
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
 * Grading & feedback API (STEP 13): teacher grades a submission (marks +
 * comments → feedback + GRADED status), edits its own feedback, students
 * read feedback on their own submissions, and teachers get a per-classroom
 * grading summary. AI never assigns grades (spec requirement).
 */
@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping("/{submissionId}")
    public ResponseEntity<ApiResponse<FeedbackResponse>> grade(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody CreateFeedbackRequest request) {
        FeedbackResponse data = feedbackService.gradeSubmission(
                principal.getUsername(), submissionId, request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Submission graded", data));
    }

    @PutMapping("/{feedbackId}")
    public ResponseEntity<ApiResponse<FeedbackResponse>> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID feedbackId,
            @Valid @RequestBody UpdateFeedbackRequest request) {
        FeedbackResponse data = feedbackService.updateFeedback(
                principal.getUsername(), feedbackId, request);
        return ResponseEntity.ok(ApiResponse.success("Feedback updated", data));
    }

    @GetMapping("/{submissionId}")
    public ResponseEntity<ApiResponse<FeedbackResponse>> getFeedback(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID submissionId) {
        FeedbackResponse data =
                feedbackService.getFeedback(principal.getUsername(), submissionId);
        return ResponseEntity.ok(ApiResponse.success("Feedback retrieved", data));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<GradingSummaryResponse>> getSummary(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam UUID classroomId) {
        GradingSummaryResponse data = feedbackService.getGradingSummary(
                principal.getUsername(), classroomId);
        return ResponseEntity.ok(ApiResponse.success("Grading summary retrieved", data));
    }
}
