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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

 *
 * <p><b>Access rules (STEP 20)</b> — enforced in {@code AiService}:
 * <ul>
 *   <li>{@code POST /assignments/{id}/explain},
 *       {@code POST /assignments/{id}/breakdown},
 *       {@code POST /assignments/{id}/breakdown/tasks} — JWT + role
 *       <b>STUDENT</b> <b>enrolled</b> in the assignment's classroom
 *       (unenrolled → 403) and assignment <b>PUBLISHED</b> (draft → 404).</li>
 *   <li>{@code POST /study-plans/generate} — STUDENT with at least one
 *       pending task (validation failures → 400/422 before any AI call).</li>
 *   <li>{@code POST /study-plans/{id}/approve}, {@code .../revise},
 *       {@code GET /study-plans/{id}} — the <b>owning student only</b>
 *       (others → 404, teachers → 403); approve/revise require DRAFT.</li>
 *   <li>{@code GET /study-plans} — returns only the caller's own plans.</li>
 * </ul>
 */
@Tag(name = "Ai")
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    // ---------- STEP 17 ----------

    @Operation(summary = "AI: explain a published assignment", description = "Enrolled STUDENT; PUBLISHED only; structured 7-field answer.")
    @PostMapping("/assignments/{id}/explain")
    public ResponseEntity<ApiResponse<AssignmentExplanationResponse>> explain(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentExplanationResponse data =
                aiService.explainAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Explanation generated", data));
    }

    // ---------- STEP 18 ----------

    @Operation(summary = "AI: break an assignment into task suggestions", description = "Enrolled STUDENT; suggestions only — nothing is saved.")
    @PostMapping("/assignments/{id}/breakdown")
    public ResponseEntity<ApiResponse<AssignmentBreakdownResponse>> breakdown(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        AssignmentBreakdownResponse data =
                aiService.breakdownAssignment(principal.getUsername(), id);
        return ResponseEntity.ok(
                ApiResponse.success("Breakdown generated (not saved)", data));
    }

    @Operation(summary = "Save selected breakdown suggestions", description = "Enrolled STUDENT; only the submitted suggestions become linked tasks (dupes skipped).")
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

    @Operation(summary = "AI: generate a study plan (DRAFT)", description = "STUDENT with pending tasks; window/hours/task-ids validated before saving.")
    @PostMapping("/study-plans/generate")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> generateStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody GenerateStudyPlanRequest request) {
        StudyPlanResponse data =
                aiService.generateStudyPlan(principal.getUsername(), request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Study plan generated as draft", data));
    }

    @Operation(summary = "Approve a draft study plan", description = "Owning student; DRAFT → APPROVED.")
    @PostMapping("/study-plans/{id}/approve")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> approveStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        StudyPlanResponse data =
                aiService.approveStudyPlan(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Study plan approved", data));
    }

    @Operation(summary = "Revise a draft study plan", description = "Owning student; DRAFT only; old plan kept as ARCHIVED history.")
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

    @Operation(summary = "Get one of my study plans", description = "Owning student only; others → 404.")
    @GetMapping("/study-plans/{id}")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> getStudyPlan(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        StudyPlanResponse data =
                aiService.getStudyPlan(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Study plan retrieved", data));
    }

    @Operation(summary = "List my study plans", description = "Only the caller's own plans.")
    @GetMapping("/study-plans")
    public ResponseEntity<ApiResponse<List<StudyPlanResponse>>> listStudyPlans(
            @AuthenticationPrincipal UserDetails principal) {
        List<StudyPlanResponse> data =
                aiService.listStudyPlans(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Study plans retrieved", data));
    }

    // ---------- "How to do this task" (planner accordion) ----------

    @Operation(summary = "AI: step-by-step guide for one study subtask",
            description = "Owning STUDENT only (foreign tasks → 404); plain-text numbered steps.")
    @PostMapping("/study-tasks/{taskId}/guide")
    public ResponseEntity<ApiResponse<com.studywork.dto.response.TaskGuideResponse>> taskGuide(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID taskId) {
        com.studywork.dto.response.TaskGuideResponse data =
                aiService.taskGuide(principal.getUsername(), taskId);
        return ResponseEntity.ok(ApiResponse.success("Task guide generated", data));
    }
}
