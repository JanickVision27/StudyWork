package com.studywork.controller;

import com.studywork.dto.ai.AssignmentBreakdownResponse;
import com.studywork.dto.ai.AssignmentExplanationResponse;
import com.studywork.dto.request.GenerateStudyPlanRequest;
import com.studywork.dto.request.ReviseStudyPlanRequest;
import com.studywork.dto.request.SaveBreakdownTasksRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.StudyPlanResponse;
import com.studywork.dto.response.StudyTaskResponse;
import com.studywork.service.AiService;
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
 * AI feature endpoints (STEPs 17–19):
 *
 * <ul>
 *   <li>{@code POST /ai/assignments/{id}/explain} — structured explanation,</li>
 *   <li>{@code POST /ai/assignments/{id}/breakdown} — suggestions only,
 *       never saved automatically,</li>
 *   <li>{@code POST /ai/assignments/{id}/breakdown/tasks} — save the
 *       student's selected suggestions,</li>
 *   <li>{@code POST /ai/study-plans/generate} · {@code /{id}/approve} ·
 *       {@code /{id}/revise} · {@code GET /{id}} · {@code GET /} — plan
 *       workflow (DRAFT → APPROVED; revisions keep history).</li>
 * </ul>
 *
 * <p>All endpoints require authentication; the service enforces student
 * role, enrolment and ownership (foreign resources → 404).</p>
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    // ---------- STEP 17 ----------

    @PostMapping("/assignments/{id}/explain")
    public ResponseEntity<ApiResponse<AssignmentExplanationResponse>> explain(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentExplanationResponse data =
                aiService.explainAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Explanation generated", data));
    }

    // ---------- STEP 18 ----------

    @PostMapping("/assignments/{id}/breakdown")
    public ResponseEntity<ApiResponse<AssignmentBreakdownResponse>> breakdown(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentBreakdownResponse data =
                aiService.breakdownAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(
                ApiResponse.success("Breakdown generated (not saved)", data));
    }

    @PostMapping("/assignments/{id}/breakdown/tasks")
    public ResponseEntity<ApiResponse<List<StudyTaskResponse>>> saveBreakdownTasks(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody SaveBreakdownTasksRequest request) {
        List<StudyTaskResponse> data = aiService.saveBreakdownTasks(
                principal.getUsername(), id, request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Selected tasks saved", data));
    }

    // ---------- STEP 19 ----------

    @PostMapping("/study-plans/generate")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> generateStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody GenerateStudyPlanRequest request) {
        StudyPlanResponse data =
                aiService.generateStudyPlan(principal.getUsername(), request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Study plan generated as draft", data));
    }

    @PostMapping("/study-plans/{id}/approve")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> approveStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        StudyPlanResponse data =
                aiService.approveStudyPlan(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Study plan approved", data));
    }

    @PostMapping("/study-plans/{id}/revise")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> reviseStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody ReviseStudyPlanRequest request) {
        StudyPlanResponse data =
                aiService.reviseStudyPlan(principal.getUsername(), id, request);
        return ResponseEntity.ok(
                ApiResponse.success("Study plan revised (new draft version)", data));
    }

    @GetMapping("/study-plans/{id}")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> getStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        StudyPlanResponse data =
                aiService.getStudyPlan(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Study plan retrieved", data));
    }

    @GetMapping("/study-plans")
    public ResponseEntity<ApiResponse<List<StudyPlanResponse>>> listStudyPlans(
            @AuthenticationPrincipal UserDetails principal) {
        List<StudyPlanResponse> data =
                aiService.listStudyPlans(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Study plans retrieved", data));
    }
}
