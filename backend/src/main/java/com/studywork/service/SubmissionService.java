package com.studywork.service;

import com.studywork.dto.request.CreateSubmissionRequest;
import com.studywork.dto.request.ResubmitRequest;
import com.studywork.dto.response.SubmissionAttemptResponse;
import com.studywork.dto.response.SubmissionResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.Submission;
import com.studywork.entity.SubmissionAttempt;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.Role;
import com.studywork.enums.SubmissionStatus;
import com.studywork.enums.SubmissionType;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.SubmissionAttemptRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Submission creation, resubmission and attempt tracking (STEP 12).
 *
 * <p>Submission rules:</p>
 * <ul>
 *   <li>students only, enrolled in the classroom, assignment must be
 *       PUBLISHED (DRAFT → 422, ARCHIVED → 422 "no longer accepts"),</li>
 *   <li>one submission per (assignment, student) — duplicates → 409,</li>
 *   <li>at least one of textResponse / fileUrl / externalLink required
 *       (400),</li>
 *   <li>first submit creates attempt #1; status = LATE when
 *       {@code submittedAt.isAfter(dueDate)} else SUBMITTED,</li>
 *   <li>resubmit appends attempt #N+1 and never overwrites earlier attempts,</li>
 *   <li>resubmission after GRADED is rejected unless the teacher requested it
 *       (status RESUBMISSION_REQUESTED); archived assignments reject
 *       resubmission too. The schema has no "unlimited resubmission" flag, so
 *       unlimited retries while ungraded are the documented default,</li>
 *   <li>visibility: submission owner or the classroom teacher; other
 *       students get 404 (existence not leaked).</li>
 * </ul>
 */
@Service
public class SubmissionService {

    private final SubmissionRepository submissionRepository;
    private final SubmissionAttemptRepository attemptRepository;
    private final AssignmentRepository assignmentRepository;
    private final ClassMemberRepository classMemberRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final NotificationService notificationService;

    public SubmissionService(SubmissionRepository submissionRepository,
                             SubmissionAttemptRepository attemptRepository,
                             AssignmentRepository assignmentRepository,
                             ClassMemberRepository classMemberRepository,
                             UserRepository userRepository,
                             EmailService emailService,
                             NotificationService notificationService) {
        this.submissionRepository = submissionRepository;
        this.attemptRepository = attemptRepository;
        this.assignmentRepository = assignmentRepository;
        this.classMemberRepository = classMemberRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.notificationService = notificationService;
    }

    private void notifyTeacher(User student, Assignment assignment) {
        notificationService.notifyTeacherNewSubmission(student, assignment);
        var classroom = assignment.getClassroom();
        User teacher = classroom == null ? null : classroom.getTeacher();
        if (teacher == null || teacher.getRole() != Role.TEACHER) return;
        String recipient = teacher.getEmail();
        if (recipient == null || recipient.isBlank()) return;
        String studentName = student.getFullName();
        String title = assignment.getTitle();
        String room = classroom.getClassName();
        UUID id = assignment.getId();
        EmailService.afterCommit(() -> emailService.sendTeacherSubmissionEmail(recipient, studentName, title, room, id));
    }

    // ------------------------------------------------------------------
    // Submit / resubmit
    // ------------------------------------------------------------------

    /**
     * POST /api/v1/submissions/assignment/{assignmentId} — creates the
     * submission plus attempt #1 with the computed SUBMITTED/LATE status.
     */
    @Transactional
    public SubmissionResponse submitAssignment(String email, UUID assignmentId,
                                               CreateSubmissionRequest request) {
        return submitAssignment(email, assignmentId, request, request.getFileUrl(), null);
    }

    @Transactional
    public SubmissionResponse submitAssignment(String email, UUID assignmentId,
            CreateSubmissionRequest request, String uploadedFileUrl, String uploadedFileName) {
        return submitAssignment(email, assignmentId, request, uploadedFileUrl, uploadedFileName, null);
    }

    @Transactional
    public SubmissionResponse submitAssignment(String email, UUID assignmentId,
            CreateSubmissionRequest request, String uploadedFileUrl, String uploadedFileName, Long uploadedFileSize) {
        User student = requireUser(email);
        requireRole(student, Role.STUDENT, "Only students can submit assignments");

        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + assignmentId.toString()));

        if (assignment.getStatus() == AssignmentStatus.DRAFT) {
            throw new BusinessRuleException(
                    "This assignment is not published yet");
        }
        if (assignment.getStatus() == AssignmentStatus.ARCHIVED) {
            throw new BusinessRuleException(
                    "This assignment is archived and no longer accepts submissions");
        }
        requireEnrolled(student, assignment);

        if (submissionRepository.findByAssignmentIdAndStudentId(
                assignmentId, student.getId()).isPresent()) {
            throw new DuplicateResourceException(
                    "You have already submitted this assignment; use resubmit instead");
        }
        boolean hasText = request.getTextResponse() != null && !request.getTextResponse().isBlank();
        boolean hasFile = uploadedFileUrl != null && !uploadedFileUrl.isBlank();
        SubmissionType type = assignment.getSubmissionType() == null ? SubmissionType.TEXT : assignment.getSubmissionType();
        if ((type == SubmissionType.TEXT && !hasText)
                || (type == SubmissionType.FILE_UPLOAD && !hasFile)
                || (type == SubmissionType.BOTH && !hasText && !hasFile)) {
            throw new BadRequestException(type == SubmissionType.FILE_UPLOAD
                    ? "Upload a file to submit this assignment"
                    : type == SubmissionType.TEXT ? "Enter a text response to submit this assignment"
                    : "Provide text or upload a file to submit this assignment");
        }
        if (type == SubmissionType.TEXT) { uploadedFileUrl = null; uploadedFileName = null; }

        LocalDateTime submittedAt = LocalDateTime.now();
        SubmissionStatus status = isLate(assignment, submittedAt)
                ? SubmissionStatus.LATE
                : SubmissionStatus.SUBMITTED;

        Submission submission = new Submission();
        submission.setAssignment(assignment);
        submission.setStudent(student);
        submission.setStatus(status);
        submission.setSubmittedAt(submittedAt);
        submission.setFileUrl(uploadedFileUrl);
        submission.setFileName(uploadedFileName);
        submission.setFileSize(uploadedFileSize);
        submission = submissionRepository.save(submission);

        SubmissionAttempt attempt = buildAttempt(submission, 1, request.getTextResponse(),
                uploadedFileUrl, request.getExternalLink(), submittedAt);
        attempt.setFileName(uploadedFileName);
        attempt.setFileSize(uploadedFileSize);
        attemptRepository.save(attempt);

        // --- Side effects (never fail the submission transaction) ---
        // 1. In-app alert for the classroom teacher (bell dropdown).
        notifyTeacher(student, assignment);
        // 2. Brevo submission receipt for the student (@Async + try-catch).
        try {
            emailService.sendSubmissionConfirmationEmail(
                    student.getEmail(),
                    student.getFullName(),
                    assignment.getTitle(),
                    assignment.getClassroom() != null
                            ? assignment.getClassroom().getClassName() : "",
                    submittedAt.format(java.time.format.DateTimeFormatter
                            .ofPattern("dd MMM yyyy, hh:mm a",
                                    java.util.Locale.ENGLISH)),
                    uploadedFileName);
        } catch (RuntimeException ex) {
            org.slf4j.LoggerFactory.getLogger(SubmissionService.class)
                    .warn("Submission confirmation email failed: {}", ex.getMessage());
        }

        return toResponse(submission);
    }

    /**
     * POST /api/v1/submissions/{id}/resubmit — owner only; appends the next
     * attempt without touching earlier ones.
     */
    @Transactional
    public SubmissionResponse resubmit(String email, UUID submissionId,
                                       ResubmitRequest request) {
        return resubmit(email, submissionId, request, request.getFileUrl(), null, null);
    }

    @Transactional
    public SubmissionResponse resubmit(String email, UUID submissionId, ResubmitRequest request,
            String uploadedFileUrl, String uploadedFileName, Long uploadedFileSize) {
        User student = requireUser(email);
        requireRole(student, Role.STUDENT, "Only students can resubmit assignments");

        Submission submission = requireSubmission(submissionId);
        // Non-owners must not learn the submission exists (404, not 403).
        if (!isOwner(student, submission)) {
            throw new ResourceNotFoundException("Submission not found: " + submissionId.toString());
        }

        Assignment assignment = submission.getAssignment();
        if (assignment.getStatus() == AssignmentStatus.ARCHIVED) {
            throw new BusinessRuleException(
                    "This assignment is archived and no longer accepts submissions");
        }
        if (submission.getStatus() == SubmissionStatus.GRADED) {
            throw new BusinessRuleException(
                    "This submission has been graded and cannot be resubmitted");
        }
        boolean hasText = request.getTextResponse() != null && !request.getTextResponse().isBlank();
        boolean hasFile = uploadedFileUrl != null && !uploadedFileUrl.isBlank();
        SubmissionType type = assignment.getSubmissionType() == null ? SubmissionType.TEXT : assignment.getSubmissionType();
        if ((type == SubmissionType.TEXT && !hasText)
                || (type == SubmissionType.FILE_UPLOAD && !hasFile)
                || (type == SubmissionType.BOTH && !hasText && !hasFile))
            throw new BadRequestException("Resubmission does not match the assignment submission format");
        if (type == SubmissionType.TEXT) { uploadedFileUrl = null; uploadedFileName = null; uploadedFileSize = null; }

        int nextAttempt = attemptRepository
                .findBySubmissionIdOrderByAttemptNumberDesc(submissionId).stream()
                .mapToInt(SubmissionAttempt::getAttemptNumber)
                .max().orElse(0) + 1;

        LocalDateTime submittedAt = LocalDateTime.now();
        SubmissionAttempt newAttempt = buildAttempt(submission, nextAttempt,
                request.getTextResponse(), uploadedFileUrl,
                request.getExternalLink(), submittedAt);
        newAttempt.setFileName(uploadedFileName);
        newAttempt.setFileSize(uploadedFileSize);
        attemptRepository.save(newAttempt);
        submission.setFileUrl(uploadedFileUrl);
        submission.setFileName(uploadedFileName);
        submission.setFileSize(uploadedFileSize);

        // RESUBMISSION_REQUESTED returns to SUBMITTED (awaiting regrade);
        // SUBMITTED/LATE keep their state; submittedAt stays at the original
        // first-submit time so lateness is judged from the first attempt.
        if (submission.getStatus() == SubmissionStatus.RESUBMISSION_REQUESTED) {
            submission.setStatus(SubmissionStatus.SUBMITTED);
            submission = submissionRepository.save(submission);
        } else {
            submissionRepository.save(submission); // touch updatedAt
        }
        notifyTeacher(student, assignment);
        return toResponse(submission);
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    /** GET /api/v1/submissions/my/assignment/{assignmentId} — own submission. */
    @Transactional(readOnly = true)
    public SubmissionResponse getMySubmission(String email, UUID assignmentId) {
        User student = requireUser(email);
        requireRole(student, Role.STUDENT, "Only students have submissions");

        Submission submission = submissionRepository
                .findByAssignmentIdAndStudentId(assignmentId, student.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "You have not submitted this assignment"));
        return toResponse(submission);
    }

    /** GET /api/v1/submissions/{id} — owner student or classroom teacher. */
    @Transactional(readOnly = true)
    public SubmissionResponse getSubmissionById(String email, UUID submissionId) {
        User user = requireUser(email);
        Submission submission = requireSubmission(submissionId);
        requireSubmissionAccess(user, submission);
        return toResponse(submission);
    }

    /** GET /api/v1/submissions/{id}/attempts — same access, ordered asc. */
    @Transactional(readOnly = true)
    public List<SubmissionAttemptResponse> getSubmissionAttempts(String email,
                                                                 UUID submissionId) {
        User user = requireUser(email);
        Submission submission = requireSubmission(submissionId);
        requireSubmissionAccess(user, submission);

        return attemptsAscending(submission).stream()
                .map(SubmissionAttemptResponse::from)
                .toList();
    }

    /** GET /api/v1/submissions/assignment/{assignmentId} — teacher, own class. */
    @Transactional(readOnly = true)
    public List<SubmissionResponse> getAssignmentSubmissions(String email,
                                                             UUID assignmentId) {
        User user = requireUser(email);
        requireRole(user, Role.TEACHER,
                "Only the classroom teacher can list submissions");

        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + assignmentId.toString()));
        if (assignment.getTeacher() == null
                || !user.getId().equals(assignment.getTeacher().getId())) {
            throw new ForbiddenException(
                    "You can only list submissions for your own assignments");
        }

        return submissionRepository.findByAssignmentId(assignmentId).stream()
                .map(this::toResponse)
                .toList();
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: email=" + email));
    }

    private Submission requireSubmission(UUID submissionId) {
        return submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found: " + submissionId.toString()));
    }

    private void requireRole(User user, Role expected, String message) {
        if (user.getRole() != expected) {
            throw new ForbiddenException(message);
        }
    }

    private void requireEnrolled(User student, Assignment assignment) {
        Classroom classroom = assignment.getClassroom();
        if (classroom == null || student.getRole() != Role.STUDENT
                || !classMemberRepository.existsByClassroomAndStudent(classroom, student)) {
            throw new ForbiddenException(
                    "You are not enrolled in the classroom for this assignment");
        }
    }

    private boolean isOwner(User student, Submission submission) {
        return submission.getStudent() != null
                && student.getId().equals(submission.getStudent().getId());
    }

    private void requireSubmissionAccess(User user, Submission submission) {
        if (isOwner(user, submission)) {
            return;
        }
        Classroom classroom = submission.getAssignment() != null
                ? submission.getAssignment().getClassroom() : null;
        boolean classroomTeacher = user.getRole() == Role.TEACHER
                && classroom != null
                && classroom.getTeacher() != null
                && user.getId().equals(classroom.getTeacher().getId());
        if (!classroomTeacher) {
            // Owners and the classroom teacher only; everyone else gets 404
            // so other students' submissions are not discoverable.
            throw new ResourceNotFoundException("Submission not found: " + submission.getId().toString());
        }
    }

    private boolean isLate(Assignment assignment, LocalDateTime submittedAt) {
        return assignment.getDueDate() != null
                && submittedAt.isAfter(assignment.getDueDate());
    }

    private SubmissionAttempt buildAttempt(Submission submission, int attemptNumber,
                                           String textResponse, String fileUrl,
                                           String externalLink,
                                           LocalDateTime submittedAt) {
        SubmissionAttempt attempt = new SubmissionAttempt();
        attempt.setSubmission(submission);
        attempt.setAttemptNumber(attemptNumber);
        attempt.setTextResponse(textResponse);
        attempt.setFileUrl(fileUrl);
        attempt.setExternalLink(externalLink);
        attempt.setSubmittedAt(submittedAt);
        return attempt;
    }

    /** Attempts ordered by attempt_number ascending (history order). */
    private List<SubmissionAttempt> attemptsAscending(Submission submission) {
        return attemptRepository
                .findBySubmissionIdOrderByAttemptNumberDesc(submission.getId()).reversed();
    }

    private SubmissionResponse toResponse(Submission submission) {
        return SubmissionResponse.from(submission, attemptsAscending(submission));
    }
}
