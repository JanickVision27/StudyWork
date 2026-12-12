package com.studywork.service;

import com.studywork.dto.request.CreateFeedbackRequest;
import com.studywork.dto.request.UpdateFeedbackRequest;
import com.studywork.dto.response.FeedbackResponse;
import com.studywork.dto.response.GradingSummaryResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.Feedback;
import com.studywork.entity.Submission;
import com.studywork.entity.User;
import com.studywork.enums.Role;
import com.studywork.enums.SubmissionStatus;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.FeedbackRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * Teacher grading and student feedback viewing (STEP 13).
 *
 * <p>Rules:</p>
 * <ul>
 *   <li>only the classroom's teacher may grade or edit feedback (403 for
 *       everyone else, 404 for submissions outside the caller's classroom),</li>
 *   <li>{@code 0 <= marksAwarded <= assignment.totalMarks} (400 on
 *       violation),</li>
 *   <li>grading creates the feedback record and flips the submission status
 *       to GRADED atomically (single transaction),</li>
 *   <li>students can only READ feedback on their own submissions,</li>
 *   <li>AI never assigns grades — grades come exclusively from this
 *       teacher-only endpoint (spec requirement; no AI path exists).</li>
 * </ul>
 */
@Service
public class FeedbackService {

    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);

    private final FeedbackRepository feedbackRepository;
    private final SubmissionRepository submissionRepository;
    private final AssignmentRepository assignmentRepository;
    private final ClassroomRepository classroomRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    public FeedbackService(FeedbackRepository feedbackRepository,
                           SubmissionRepository submissionRepository,
                           AssignmentRepository assignmentRepository,
                           ClassroomRepository classroomRepository,
                           UserRepository userRepository,
                           EmailService emailService) {
        this.feedbackRepository = feedbackRepository;
        this.submissionRepository = submissionRepository;
        this.assignmentRepository = assignmentRepository;
        this.classroomRepository = classroomRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    // ------------------------------------------------------------------
    // Grading (teacher only)
    // ------------------------------------------------------------------

    /**
     * POST /api/v1/feedback/{submissionId} — classroom teacher grades the
     * submission: feedback record + status → GRADED in one transaction.
     */
    @Transactional
    public FeedbackResponse gradeSubmission(String email, UUID submissionId,
                                            CreateFeedbackRequest request) {
        User teacher = requireUser(email);
        requireRole(teacher, Role.TEACHER, "Only teachers can grade submissions");

        Submission submission = requireSubmission(submissionId);
        requireClassroomTeacher(teacher, submission,
                "Only the classroom teacher can grade this submission");

        Assignment assignment = submission.getAssignment();
        validateMarks(request.getMarksAwarded(), assignment);

        if (feedbackRepository.findBySubmissionId(submissionId).isPresent()) {
            throw new DuplicateResourceException(
                    "This submission has already been graded; use update instead");
        }

        Feedback feedback = new Feedback();
        feedback.setSubmission(submission);
        feedback.setTeacher(teacher);
        feedback.setMarksAwarded(request.getMarksAwarded());
        feedback.setComments(request.getComments());
        Feedback saved = feedbackRepository.save(feedback);

        submission.setStatus(SubmissionStatus.GRADED);
        submissionRepository.save(submission);

        log.info("Graded submission {} with {}/{} marks by teacher {}",
                submissionId, request.getMarksAwarded(),
                assignment.getTotalMarks(), teacher.getEmail());

        // Brevo "grade published" email to the student (@Async + try-catch so
        // network issues can never roll back the grading transaction).
        notifyStudentOfGrade(submission, assignment, request, saved);

        return FeedbackResponse.from(saved);
    }

    /** Fires the async grade-published email; failures are logged, never thrown. */
    private void notifyStudentOfGrade(Submission submission, Assignment assignment,
                                      CreateFeedbackRequest request, Feedback saved) {
        try {
            User student = submission.getStudent();
            if (student == null || student.getEmail() == null) return;
            int score = request.getMarksAwarded() == null ? 0
                    : request.getMarksAwarded().setScale(0,
                            java.math.RoundingMode.HALF_UP).intValue();
            int maxScore = assignment.getTotalMarks() == null ? 0
                    : assignment.getTotalMarks().setScale(0,
                            java.math.RoundingMode.HALF_UP).intValue();
            emailService.sendGradePublishedEmail(
                    student.getEmail(),
                    student.getFullName(),
                    assignment.getTitle(),
                    assignment.getClassroom() != null
                            ? assignment.getClassroom().getClassName() : "",
                    score,
                    maxScore,
                    saved.getComments());
        } catch (RuntimeException ex) {
            log.warn("Grade published email failed for submission {}: {}",
                    submission.getId(), ex.getMessage());
        }
    }

    /**
     * PUT /api/v1/feedback/{feedbackId} — only the original grading teacher;
     * marks re-validated against the assignment maximum. Updated in place
     * (updatedAt timestamp tracks the change; the previous values are logged).
     */
    @Transactional
    public FeedbackResponse updateFeedback(String email, UUID feedbackId,
                                           UpdateFeedbackRequest request) {
        User teacher = requireUser(email);
        requireRole(teacher, Role.TEACHER, "Only teachers can update feedback");

        Feedback feedback = feedbackRepository.findById(feedbackId)
                .orElseThrow(() -> new ResourceNotFoundException("Feedback not found: " + feedbackId.toString()));
        if (feedback.getTeacher() == null
                || !teacher.getId().equals(feedback.getTeacher().getId())) {
            throw new ForbiddenException(
                    "Only the teacher who created this feedback can modify it");
        }

        Submission submission = feedback.getSubmission();
        Assignment assignment = submission != null ? submission.getAssignment() : null;
        validateMarks(request.getMarksAwarded(), assignment);

        log.info("Feedback {} updated: marks {} -> {}, comments changed={}",
                feedbackId, feedback.getMarksAwarded(), request.getMarksAwarded(),
                !java.util.Objects.equals(feedback.getComments(), request.getComments()));

        feedback.setMarksAwarded(request.getMarksAwarded());
        feedback.setComments(request.getComments());
        Feedback saved = feedbackRepository.save(feedback);
        return FeedbackResponse.from(saved);
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    /** GET /api/v1/feedback/{submissionId} — submission owner or teacher. */
    @Transactional(readOnly = true)
    public FeedbackResponse getFeedback(String email, UUID submissionId) {
        User user = requireUser(email);
        Submission submission = requireSubmission(submissionId);
        requireSubmissionAccess(user, submission,
                "You do not have access to this submission's feedback");

        Feedback feedback = feedbackRepository.findBySubmissionId(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Feedback for submission not found: " + submissionId.toString()));
        return FeedbackResponse.from(feedback);
    }

    /** GET /api/v1/feedback/summary?classroomId= — teacher, own classroom. */
    @Transactional(readOnly = true)
    public GradingSummaryResponse getGradingSummary(String email, UUID classroomId) {
        User teacher = requireUser(email);
        requireRole(teacher, Role.TEACHER,
                "Only teachers can view grading summaries");

        Classroom classroom = classroomRepository.findById(classroomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom not found: " + classroomId.toString()));
        if (classroom.getTeacher() == null
                || !teacher.getId().equals(classroom.getTeacher().getId())) {
            throw new ForbiddenException(
                    "Only the classroom teacher can view this summary");
        }

        long total = 0;
        long graded = 0;
        BigDecimal marksSum = BigDecimal.ZERO;

        for (Assignment assignment : assignmentRepository.findByClassroomId(classroomId)) {
            for (Submission submission : submissionRepository
                    .findByAssignmentId(assignment.getId())) {
                total++;
                if (submission.getStatus() == SubmissionStatus.GRADED) {
                    graded++;
                    Feedback feedback = feedbackRepository
                            .findBySubmissionId(submission.getId()).orElse(null);
                    if (feedback != null && feedback.getMarksAwarded() != null) {
                        marksSum = marksSum.add(feedback.getMarksAwarded());
                    }
                }
            }
        }
        long pending = total - graded;
        BigDecimal average = graded == 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : marksSum.divide(BigDecimal.valueOf(graded), 2, RoundingMode.HALF_UP);

        return new GradingSummaryResponse(classroomId, total, graded, pending, average);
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

    private void requireClassroomTeacher(User teacher, Submission submission,
                                         String message) {
        Classroom classroom = submission.getAssignment() != null
                ? submission.getAssignment().getClassroom() : null;
        if (classroom == null || classroom.getTeacher() == null
                || !teacher.getId().equals(classroom.getTeacher().getId())) {
            throw new ForbiddenException(message);
        }
    }

    private void requireSubmissionAccess(User user, Submission submission,
                                         String message) {
        boolean owner = submission.getStudent() != null
                && user.getId().equals(submission.getStudent().getId());
        if (owner) {
            return;
        }
        Classroom classroom = submission.getAssignment() != null
                ? submission.getAssignment().getClassroom() : null;
        boolean classroomTeacher = user.getRole() == Role.TEACHER
                && classroom != null
                && classroom.getTeacher() != null
                && user.getId().equals(classroom.getTeacher().getId());
        if (!classroomTeacher) {
            throw new ResourceNotFoundException("Submission not found: " + submission.getId().toString());
        }
    }

    /** 0 <= marks <= assignment.totalMarks (400 on violation). */
    private void validateMarks(BigDecimal marks, Assignment assignment) {
        if (marks == null) {
            throw new BadRequestException("Marks awarded are required");
        }
        if (marks.signum() < 0) {
            throw new BadRequestException("Marks awarded must be 0 or greater");
        }
        if (assignment == null || assignment.getTotalMarks() == null) {
            throw new BadRequestException("Assignment marks are not configured");
        }
        if (marks.compareTo(assignment.getTotalMarks()) > 0) {
            throw new BadRequestException(String.format(
                    "Marks awarded (%s) cannot exceed the assignment total (%s)",
                    marks, assignment.getTotalMarks()));
        }
    }
}
