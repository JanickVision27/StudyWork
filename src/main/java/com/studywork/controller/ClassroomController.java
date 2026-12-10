package com.studywork.controller;

import com.studywork.dto.request.CreateClassroomRequest;
import com.studywork.dto.request.JoinClassroomRequest;
import com.studywork.dto.request.UpdateClassroomRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.ClassMemberResponse;
import com.studywork.dto.response.ClassroomResponse;
import com.studywork.service.ClassroomService;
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
 */
@RestController
@RequestMapping("/api/v1/classrooms")
public class ClassroomController {

    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ClassroomResponse>> createClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody CreateClassroomRequest request) {
        ClassroomResponse data =
                classroomService.createClassroom(principal.getUsername(), request);
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Classroom created", data));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ClassroomResponse>>> getClassrooms(
            @AuthenticationPrincipal UserDetails principal) {
        List<ClassroomResponse> data =
                classroomService.getClassrooms(principal.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Classrooms retrieved", data));
    }

    @PostMapping("/join")
    public ResponseEntity<ApiResponse<ClassroomResponse>> joinClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody JoinClassroomRequest request) {
        ClassroomResponse data =
                classroomService.joinClassroom(principal.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.success("Joined classroom", data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ClassroomResponse>> getClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        ClassroomResponse data =
                classroomService.getClassroomById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Classroom retrieved", data));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ClassroomResponse>> updateClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateClassroomRequest request) {
        ClassroomResponse data =
                classroomService.updateClassroom(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Classroom updated", data));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<ClassroomResponse>> deleteClassroom(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        ClassroomService.DeleteResult result =
                classroomService.deleteClassroom(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success(result.message(), result.data()));
    }

    @GetMapping("/{id}/members")
    public ResponseEntity<ApiResponse<List<ClassMemberResponse>>> getMembers(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        List<ClassMemberResponse> data =
                classroomService.getClassroomMembers(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Members retrieved", data));
    }

    @DeleteMapping("/{id}/members/{studentId}")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @PathVariable UUID studentId) {
        classroomService.removeMember(principal.getUsername(), id, studentId);
        return ResponseEntity.ok(ApiResponse.success("Member removed", null));
    }
}
