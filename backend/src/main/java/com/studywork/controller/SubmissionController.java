package com.studywork.controller;

import com.studywork.dto.request.CreateSubmissionRequest;
import com.studywork.dto.request.ResubmitRequest;
import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.SubmissionAttemptResponse;
import com.studywork.dto.response.SubmissionResponse;
import com.studywork.service.SubmissionService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import com.studywork.exception.BadRequestException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Submission workflow API (STEP 12): first submission (attempt #1),
 * resubmission (attempt #N+1), reads for owner/classroom teacher, and the
 * teacher's per-assignment submission list.

 *
 * <p><b>Access rules (STEP 20)</b> — enforced in {@code SubmissionService}:
 * <ul>
 *   <li>{@code POST /assignment/{assignmentId}} — role <b>STUDENT</b>,
 *       enrolled in the assignment's classroom (unenrolled → 403),
 *       assignment PUBLISHED.</li>
 *   <li>{@code POST /{id}/resubmit} — the <b>owning student only</b>
 *       (other students → 404, no existence leak).</li>
 *   <li>{@code GET /my/assignment/{assignmentId}} — STUDENT's own
 *       submission (404 when none/other's).</li>
 *   <li>{@code GET /{id}}, {@code GET /{id}/attempts} — owning student
 *       <b>or</b> the teacher who owns the submission's classroom
 *       (403/404 otherwise).</li>
 *   <li>{@code GET /assignment/{assignmentId}} — role <b>TEACHER</b> who
 *       owns the assignment's classroom (other teachers → 403).</li>
 * </ul>
 */
@Tag(name = "Submission")
@RestController
@RequestMapping("/api/v1/submissions")
public class SubmissionController {

    private final SubmissionService submissionService;
    private final Path uploadsDirectory;

    public SubmissionController(SubmissionService submissionService,
            @Value("${app.uploads.directory:uploads}") String uploadsDirectory) {
        this.submissionService = submissionService;
        this.uploadsDirectory = Path.of(uploadsDirectory).toAbsolutePath().normalize().resolve("submissions");
    }

    @Operation(summary = "Submit work for an assignment", description = "Enrolled STUDENT; assignment must be PUBLISHED; first submission only.")
    @PostMapping(value = {"/assignment/{assignmentId}", "/{assignmentId}"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<SubmissionResponse>> submit(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID assignmentId,
            @RequestParam(required = false) String content,
            @RequestParam(required = false) MultipartFile file) {
        if (file != null && !file.isEmpty() && file.getSize() > 25L * 1024 * 1024) {
            throw new BadRequestException("Submission files must be 25 MB or smaller");
        }
        String fileUrl = null;
        String originalName = null;
        Long fileSize = null;
        if (file != null && !file.isEmpty()) {
            originalName = Path.of(file.getOriginalFilename() == null ? "submission" : file.getOriginalFilename()).getFileName().toString();
            fileSize = file.getSize();
            String lower = originalName.toLowerCase(java.util.Locale.ROOT);
            if (!(lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".tar.gz") || lower.endsWith(".pdf")))
                throw new BadRequestException("Supported files: .zip, .rar, .tar.gz, .pdf");
            String suffix = lower.endsWith(".tar.gz") ? ".tar.gz" : lower.substring(lower.lastIndexOf('.'));
            String stored = UUID.randomUUID() + suffix;
            try {
                Files.createDirectories(uploadsDirectory);
                file.transferTo(uploadsDirectory.resolve(stored));
            } catch (java.io.IOException ex) {
                throw new BadRequestException("Could not store uploaded submission file");
            }
            fileUrl = "/uploads/submissions/" + stored;
        }
        CreateSubmissionRequest request = new CreateSubmissionRequest();
        request.setTextResponse(content);
        SubmissionResponse data;
        try {
            data = submissionService.submitAssignment(
                    principal.getUsername(), assignmentId, request, fileUrl, originalName, fileSize);
            if (fileUrl != null && data.getFileUrl() == null) deleteStoredFile(fileUrl);
        } catch (RuntimeException exception) {
            if (fileUrl != null) {
                deleteStoredFile(fileUrl);
            }
            throw exception;
        }
        return ResponseEntity.status(201)
                .body(ApiResponse.success("Submission recorded", data));
    }

    @PostMapping(value = {"/assignment/{assignmentId}", "/{assignmentId}"}, consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<SubmissionResponse>> submitJson(
            @AuthenticationPrincipal UserDetails principal, @PathVariable UUID assignmentId,
            @Valid @RequestBody CreateSubmissionRequest request) {
        SubmissionResponse data = submissionService.submitAssignment(principal.getUsername(), assignmentId, request);
        return ResponseEntity.status(201).body(ApiResponse.success("Submission recorded", data));
    }

    @Operation(summary = "Add a new attempt to an own submission", description = "Owning student only (others → 404); graded submissions locked.")
    @PostMapping(value = "/{id}/resubmit", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<SubmissionResponse>> resubmit(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id,
            @Valid @RequestBody ResubmitRequest request) {
        SubmissionResponse data =
                submissionService.resubmit(principal.getUsername(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Resubmission recorded", data));
    }

    @PostMapping(value = "/{id}/resubmit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<SubmissionResponse>> resubmitMultipart(
            @AuthenticationPrincipal UserDetails principal, @PathVariable UUID id,
            @RequestParam(required = false) String content, @RequestParam(required = false) MultipartFile file) {
        if (file != null && !file.isEmpty() && file.getSize() > 25L * 1024 * 1024)
            throw new BadRequestException("Submission files must be 25 MB or smaller");
        String url = null, name = null;
        Long size = null;
        if (file != null && !file.isEmpty()) {
            name = Path.of(file.getOriginalFilename() == null ? "submission" : file.getOriginalFilename()).getFileName().toString();
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!(lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".tar.gz") || lower.endsWith(".pdf")))
                throw new BadRequestException("Supported files: .zip, .rar, .tar.gz, .pdf");
            String ext = lower.endsWith(".tar.gz") ? ".tar.gz" : lower.substring(lower.lastIndexOf('.'));
            String stored = UUID.randomUUID() + ext;
            try { Files.createDirectories(uploadsDirectory); file.transferTo(uploadsDirectory.resolve(stored)); }
            catch (java.io.IOException ex) { throw new BadRequestException("Could not store uploaded submission file"); }
            url = "/uploads/submissions/" + stored; size = file.getSize();
        }
        ResubmitRequest request = new ResubmitRequest();
        request.setTextResponse(content);
        try {
            SubmissionResponse data = submissionService.resubmit(principal.getUsername(), id, request, url, name, size);
            if (url != null && data.getFileUrl() == null) deleteStoredFile(url);
            return ResponseEntity.ok(ApiResponse.success("Resubmission recorded", data));
        } catch (RuntimeException exception) {
            if (url != null) deleteStoredFile(url);
            throw exception;
        }
    }

    private void deleteStoredFile(String fileUrl) {
        try { Files.deleteIfExists(uploadsDirectory.resolve(Path.of(fileUrl).getFileName())); }
        catch (java.io.IOException ignored) { }
    }

    @Operation(summary = "Get my submission for an assignment", description = "STUDENT's own submission; 404 when none.")
    @GetMapping("/my/assignment/{assignmentId}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> getMySubmission(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID assignmentId) {
        SubmissionResponse data = submissionService.getMySubmission(
                principal.getUsername(), assignmentId);
        return ResponseEntity.ok(ApiResponse.success("Submission retrieved", data));
    }

    @Operation(summary = "Get a submission by id", description = "Owning student or the classroom teacher; others → 404.")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SubmissionResponse>> getSubmission(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        SubmissionResponse data =
                submissionService.getSubmissionById(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Submission retrieved", data));
    }

    @Operation(summary = "List the attempts of a submission", description = "Owning student or classroom teacher.")
    @GetMapping("/{id}/attempts")
    public ResponseEntity<ApiResponse<List<SubmissionAttemptResponse>>> getAttempts(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID id) {
        List<SubmissionAttemptResponse> data =
                submissionService.getSubmissionAttempts(principal.getUsername(), id);
        return ResponseEntity.ok(ApiResponse.success("Attempts retrieved", data));
    }

    @Operation(summary = "List all submissions for an assignment", description = "TEACHER who owns the assignment's classroom.")
    @GetMapping("/assignment/{assignmentId}")
    public ResponseEntity<ApiResponse<List<SubmissionResponse>>> getAssignmentSubmissions(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID assignmentId) {
        List<SubmissionResponse> data = submissionService.getAssignmentSubmissions(
                principal.getUsername(), assignmentId);
        return ResponseEntity.ok(ApiResponse.success("Submissions retrieved", data));
    }
}
