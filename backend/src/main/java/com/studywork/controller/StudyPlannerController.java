package com.studywork.controller;

import com.studywork.dto.request.PlannerChatRequest;
import com.studywork.dto.request.PlannerGenerateRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.PlannerAssignmentResponse;
import com.studywork.dto.response.PlannerChatResponse;
import com.studywork.dto.response.PlannerDraft;
import com.studywork.dto.response.StudyPlanResponse;
import com.studywork.service.PlannerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/study-plans")
public class StudyPlannerController {
    private final PlannerService planner;
    public StudyPlannerController(PlannerService planner) { this.planner = planner; }

    @GetMapping("/assignments")
    public ResponseEntity<ApiResponse<List<PlannerAssignmentResponse>>> assignments(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(ApiResponse.success("Assignments retrieved", planner.assignmentsFor(user.getUsername())));
    }
    @PostMapping("/generate")
    public ResponseEntity<ApiResponse<PlannerDraft>> generate(@AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody PlannerGenerateRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Draft plan generated", planner.generate(user.getUsername(), request)));
    }
    @PostMapping("/chat-modify")
    public ResponseEntity<ApiResponse<PlannerChatResponse>> modify(@AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody PlannerChatRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Draft plan updated", planner.modify(user.getUsername(), request)));
    }
    @PostMapping("/approve")
    public ResponseEntity<ApiResponse<StudyPlanResponse>> approve(@AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody PlannerDraft request) {
        return ResponseEntity.ok(ApiResponse.success("Plan approved and synced to calendar", planner.approve(user.getUsername(), request)));
    }
    @PutMapping("/draft")
    public ResponseEntity<ApiResponse<PlannerDraft>> updateDraft(@AuthenticationPrincipal UserDetails user,
            @RequestBody PlannerDraft request) {
        return ResponseEntity.ok(ApiResponse.success("Draft updated", planner.validateDraft(user.getUsername(), request)));
    }
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@AuthenticationPrincipal UserDetails user, @PathVariable UUID id) {
        planner.deletePlan(user.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Study plan and pending tasks removed", null));
    }
}
