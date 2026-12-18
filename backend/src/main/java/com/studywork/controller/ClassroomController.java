package com.studywork.controller;

import com.studywork.dto.request.CreateClassroomRequest;
import com.studywork.dto.request.JoinClassroomRequest;
import com.studywork.dto.request.UpdateClassroomRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.ClassMemberResponse;
import com.studywork.dto.response.ClassroomResponse;
import com.studywork.service.ClassroomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Classroom management API (STEP 10): create, list, read, update, delete,
 * student joining and member management.
 *
 * <p>All endpoints resolve the caller from the JWT principal (email).
 * Access control lives in {@link ClassroomService}: TEACHER-only create,
 * owner-only update/delete/members, STUDENT-only join.</p>

 *
 * <p><b>Access rules (STEP 20)</b> — enforced in {@code ClassroomService}:
 * <ul>
 *   <li>{@code POST /} — JWT + role <b>TEACHER</b> (students → 403).</li>
 *   <li>{@code GET /} — JWT; students receive only classrooms they are
 *       enrolled in, teachers only classrooms they own.</li>
 *   <li>{@code POST /join} — JWT + role <b>STUDENT</b> (teachers → 403);
 *       unknown join code → 404.</li>
 *   <li>{@code GET /{id}} — owner teacher <b>or</b> enrolled student
 *       (403 otherwise).</li>
 *   <li>{@code PUT /{id}}, {@code DELETE /{id}}, {@code GET /{id}/members},
 *       {@code DELETE /{id}/members/{studentId}} — <b>owner teacher only</b>
 *       (any other teacher/student → 403).</li>
 * </ul>
 */
@Tag(name = "Classroom")
@RestController
@RequestMapping("/api/v1/classrooms")
public class ClassroomController {

    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @Operation(summary = "Create a classroom", description = "Authenticated TEACHER only. Generates a unique subject-prefixed join code.")
    @PostMapping
    public ResponseEntity<ApiResponse<ClassroomResponse>> createClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody CreateClassroomRequest request) {
        ClassroomResponse data =
                classroomService.createClassroom(principal.getUsername(), request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Classroom created", data));
    }

    @Operation(summary = "List my classrooms", description = "STUDENT: enrolled classrooms. TEACHER: classrooms they own.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ClassroomResponse>>> getClassrooms(
            @AuthenticationPrincipal UserDetails principal) {
        List<ClassroomResponse> data =
                classroomService.getClassrooms(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Classrooms retrieved", data));
    }

    @Operation(summary = "Join a classroom by code", description = "Authenticated STUDENT only. Unknown code → 404, duplicate → 409.")
    @PostMapping("/join")
    public ResponseEntity<ApiResponse<ClassroomResponse>> joinClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody JoinClassroomRequest request) {
        ClassroomResponse data =
                classroomService.joinClassroom(principal.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.success("Joined classroom", data));
    }

    @Operation(summary = "Get one classroom", description = "Owner teacher or enrolled student; others → 403.")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ClassroomResponse>> getClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        ClassroomResponse data =
                classroomService.getClassroomById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Classroom retrieved", data));
    }

    @Operation(summary = "Update a classroom", description = "Owner teacher only; others → 403.")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ClassroomResponse>> updateClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateClassroomRequest request) {
        ClassroomResponse data =
                classroomService.updateClassroom(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Classroom updated", data));
    }

    @Operation(summary = "Delete a classroom", description = "Owner teacher only; cascades per assignment/submission rules.")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<ClassroomResponse>> deleteClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        ClassroomService.DeleteResult result =
                classroomService.deleteClassroom(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success(result.message(), result.data()));
    }

    @Operation(summary = "List classroom members", description = "Owner teacher only.")
    @GetMapping("/{id}/members")
    public ResponseEntity<ApiResponse<List<ClassMemberResponse>>> getMembers(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        List<ClassMemberResponse> data =
                classroomService.getClassroomMembers(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Members retrieved", data));
    }

    @Operation(summary = "Remove a student from the classroom", description = "Owner teacher only.")
    @DeleteMapping("/{id}/members/{studentId}")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @PathVariable UUID studentId) {
        classroomService.removeMember(principal.getUsername(), id, studentId);
        return ResponseEntity.ok(ApiResponse.success("Member removed", null));
    }
}
