package com.studywork.controller;

import com.studywork.dto.request.CreateFeedbackRequest;
import com.studywork.dto.request.UpdateFeedbackRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.FeedbackResponse;
import com.studywork.dto.response.GradingSummaryResponse;
import com.studywork.service.FeedbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

 *
 * <p><b>Access rules (STEP 20)</b> — enforced in {@code FeedbackService}:
 * <ul>
 *   <li>{@code POST /{submissionId}} (grade) — role <b>TEACHER</b> who owns
 *       the submission's classroom (students → 403, other teachers → 403).
 *       AI never grades (no AI path exists).</li>
 *   <li>{@code PUT /{feedbackId}} — the <b>creating teacher only</b>
 *       (other teachers → 403, students → 403).</li>
 *   <li>{@code GET /{submissionId}} — owning student <b>or</b> classroom
 *       teacher.</li>
 *   <li>{@code GET /summary} — role <b>TEACHER</b> who owns
 *       {@code classroomId} (403 otherwise).</li>
 * </ul>
 */
@Tag(name = "Feedback")
@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    private final FeedbackService feedbackService;

    public FeedbackController(FeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @Operation(summary = "Grade a submission (create feedback)", description = "TEACHER who owns the submission's classroom; 0 ≤ marks ≤ totalMarks.")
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

    @Operation(summary = "Update existing feedback", description = "The creating teacher only; marks re-validated.")
    @PutMapping("/{feedbackId}")
    public ResponseEntity<ApiResponse<FeedbackResponse>> update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID feedbackId,
            @Valid @RequestBody UpdateFeedbackRequest request) {
        FeedbackResponse data = feedbackService.updateFeedback(
                principal.getUsername(), feedbackId, request);
        return ResponseEntity.ok(ApiResponse.success("Feedback updated", data));
    }

    @Operation(summary = "Get the feedback of a submission", description = "Owning student or classroom teacher.")
    @GetMapping("/{submissionId}")
    public ResponseEntity<ApiResponse<FeedbackResponse>> getFeedback(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID submissionId) {
        FeedbackResponse data =
                feedbackService.getFeedback(principal.getUsername(), submissionId);
        return ResponseEntity.ok(ApiResponse.success("Feedback retrieved", data));
    }

    @Operation(summary = "Grading summary for a classroom", description = "TEACHER who owns classroomId.")
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<GradingSummaryResponse>> getSummary(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam UUID classroomId) {
        GradingSummaryResponse data = feedbackService.getGradingSummary(
                principal.getUsername(), classroomId);
        return ResponseEntity.ok(ApiResponse.success("Grading summary retrieved", data));
    }
}
