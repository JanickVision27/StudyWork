package com.studywork.service;

import com.studywork.dto.request.CreateAssignmentRequest;
import com.studywork.dto.request.UpdateAssignmentRequest;
import com.studywork.dto.response.AssignmentResponse;
import com.studywork.dto.response.AssignmentSummaryResponse;
import com.studywork.dto.response.PageResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.AssignmentAttachment;
import com.studywork.entity.Classroom;
import com.studywork.entity.StudyTask;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.Role;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentAttachmentRepository;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Assignment CRUD, publish/archive workflow (STEP 11).
 *
 * <p>Visibility rules:</p>
 * <ul>
 *   <li>DRAFT assignments are invisible to students everywhere (list, detail,
 *       classroom list) — a student request for a draft returns 404 so its
 *       existence is not leaked,</li>
 *   <li>students only ever see assignments of classrooms they are enrolled
 *       in,</li>
 *   <li>ARCHIVED assignments stay visible read-only but reject new
 *       submissions (enforced in SubmissionService),</li>
 *   <li>only the owning classroom teacher may create/update/publish/archive/
 *       delete (others get 403).</li>
 * </ul>
 *
 * <p>Create requires {@code totalMarks > 0} and a future {@code dueDate}
 * (400 on violation). Updates never touch submissions. Delete with existing
 * submissions archives instead (submission history preserved).</p>
 */
@Service
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final AssignmentAttachmentRepository attachmentRepository;
    private final ClassroomRepository classroomRepository;
    private final ClassMemberRepository classMemberRepository;
    private final SubmissionRepository submissionRepository;
    private final StudyTaskRepository studyTaskRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    @Autowired
    public AssignmentService(AssignmentRepository assignmentRepository,
                             AssignmentAttachmentRepository attachmentRepository,
                             ClassroomRepository classroomRepository,
                             ClassMemberRepository classMemberRepository,
                             SubmissionRepository submissionRepository,
                             StudyTaskRepository studyTaskRepository,
                             UserRepository userRepository,
                             EmailService emailService) {
        this.assignmentRepository = assignmentRepository;
        this.attachmentRepository = attachmentRepository;
        this.classroomRepository = classroomRepository;
        this.classMemberRepository = classMemberRepository;
        this.submissionRepository = submissionRepository;
        this.studyTaskRepository = studyTaskRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    /** Compatibility constructor for focused service tests. */
    public AssignmentService(AssignmentRepository assignmentRepository,
                             AssignmentAttachmentRepository attachmentRepository,
                             ClassroomRepository classroomRepository,
                             ClassMemberRepository classMemberRepository,
                             SubmissionRepository submissionRepository,
                             StudyTaskRepository studyTaskRepository,
                             UserRepository userRepository) {
        this(assignmentRepository, attachmentRepository, classroomRepository, classMemberRepository,
                submissionRepository, studyTaskRepository, userRepository,
                new EmailService("", "", "StudyWork"));
    }

    // ------------------------------------------------------------------
    // Create / read
    // ------------------------------------------------------------------

    /**
     * POST /api/v1/assignments/classroom/{classroomId} — teacher owns the
     * classroom; status starts as DRAFT.
     */
    @Transactional
    public AssignmentResponse createAssignment(String email, UUID classroomId,
                                               CreateAssignmentRequest request) {
        User teacher = requireUser(email);
        requireRole(teacher, Role.TEACHER, "Only teachers can create assignments");

        Classroom classroom = requireClassroom(classroomId);
        requireOwner(teacher, classroom,
                "Only the classroom teacher can create assignments here");

        validateMarks(request.getTotalMarks());
        validateFutureDueDate(request.getDueDate());

        Assignment assignment = new Assignment();
        assignment.setClassroom(classroom);
        assignment.setTeacher(teacher);
        assignment.setTitle(request.getTitle().trim());
        assignment.setDescription(request.getDescription());
        assignment.setInstructions(request.getInstructions());
        assignment.setTotalMarks(request.getTotalMarks());
        assignment.setDueDate(request.getDueDate());
        assignment.setSubmissionType(request.getSubmissionType() == null ? com.studywork.enums.SubmissionType.TEXT : request.getSubmissionType());
        assignment.setStatus(AssignmentStatus.DRAFT);

        Assignment saved = assignmentRepository.save(assignment);
        return AssignmentResponse.from(saved, List.of());
    }

    /**
     * GET /api/v1/assignments — paginated. TEACHER: own assignments across
     * classrooms. STUDENT: PUBLISHED assignments of enrolled classrooms only.
     */
    @Transactional(readOnly = true)
    public PageResponse<AssignmentSummaryResponse> getAssignments(String email,
                                                                  Pageable pageable) {
        User user = requireUser(email);
        if (user.getRole() == Role.ADMIN) {
            throw new ForbiddenException("Administrators cannot access portal assignments");
        }
        Page<Assignment> page;
        if (user.getRole() == Role.TEACHER) {
            page = assignmentRepository.findByTeacherId(user.getId(), pageable);
        } else {
            List<UUID> enrolledClassroomIds = enrolledClassroomIds(user);
            page = assignmentRepository.findByClassroomIdInAndStatus(
                    enrolledClassroomIds, AssignmentStatus.PUBLISHED, pageable);
        }
        return PageResponse.from(page, AssignmentSummaryResponse::from);
    }

    /**
     * GET /api/v1/assignments/{id} — owner teacher, or enrolled student for
     * non-DRAFT assignments (drafts return 404 to students).
     */
    @Transactional(readOnly = true)
    public AssignmentResponse getAssignmentById(String email, UUID assignmentId) {
        User user = requireUser(email);
        Assignment assignment = requireAssignment(assignmentId);
        requireAssignmentAccess(user, assignment);
        return AssignmentResponse.from(assignment,
                attachmentRepository.findByAssignmentId(assignmentId));
    }

    /**
     * GET /api/v1/assignments/classroom/{classroomId} — role-specific
     * visibility (drafts hidden from students), paginated.
     */
    @Transactional(readOnly = true)
    public PageResponse<AssignmentSummaryResponse> getClassroomAssignments(
            String email, UUID classroomId, Pageable pageable) {
        User user = requireUser(email);
        Classroom classroom = requireClassroom(classroomId);
        requireClassroomAccess(user, classroom,
                "You are not a member of this classroom");

        Page<Assignment> page;
        if (user.getRole() == Role.TEACHER
                && classroom.getTeacher() != null
                && user.getId().equals(classroom.getTeacher().getId())) {
            page = assignmentRepository.findByClassroomId(classroomId, pageable);
        } else {
            // Students: everything except DRAFT.
            page = assignmentRepository.findByClassroomIdAndStatusNot(
                    classroomId, AssignmentStatus.DRAFT, pageable);
        }
        return PageResponse.from(page, AssignmentSummaryResponse::from);
    }

    // ------------------------------------------------------------------
    // Update / publish / archive / delete
    // ------------------------------------------------------------------

    /** PUT /api/v1/assignments/{id} — owner only; submissions untouched. */
    @Transactional
    public AssignmentResponse updateAssignment(String email, UUID assignmentId,
                                               UpdateAssignmentRequest request) {
        User user = requireUser(email);
        Assignment assignment = requireAssignment(assignmentId);
        requireAssignmentOwner(user, assignment,
                "Only the classroom teacher can update this assignment");

        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            assignment.setTitle(request.getTitle().trim());
        }
        if (request.getDescription() != null) {
            assignment.setDescription(request.getDescription());
        }
        if (request.getInstructions() != null) {
            assignment.setInstructions(request.getInstructions());
        }
        if (request.getTotalMarks() != null) {
            validateMarks(request.getTotalMarks());
            assignment.setTotalMarks(request.getTotalMarks());
        }
        if (request.getDueDate() != null) {
            validateFutureDueDate(request.getDueDate());
            assignment.setDueDate(request.getDueDate());
        }
        if (request.getSubmissionType() != null) assignment.setSubmissionType(request.getSubmissionType());
        // Submissions are never modified by an assignment update.
        Assignment saved = assignmentRepository.save(assignment);
        return AssignmentResponse.from(saved,
                attachmentRepository.findByAssignmentId(assignmentId));
    }

    /** POST /api/v1/assignments/{id}/publish — owner; DRAFT → PUBLISHED. */
    @Transactional
    public AssignmentResponse publishAssignment(String email, UUID assignmentId) {
        User user = requireUser(email);
        Assignment assignment = requireAssignment(assignmentId);
        requireAssignmentOwner(user, assignment,
                "Only the classroom teacher can publish this assignment");

        if (assignment.getStatus() != AssignmentStatus.DRAFT) {
            throw new BusinessRuleException(
                    "Only draft assignments can be published (current status: "
                            + assignment.getStatus() + ")");
        }
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        Assignment saved = assignmentRepository.save(assignment);
        notifyEnrolledStudents(saved);
        return AssignmentResponse.from(saved,
                attachmentRepository.findByAssignmentId(assignmentId));
    }

    private void notifyEnrolledStudents(Assignment assignment) {
        try {
            Classroom classroom = assignment.getClassroom();
            String dueDate = assignment.getDueDate() == null ? "Not specified" : assignment.getDueDate().toString();
            Integer score = assignment.getTotalMarks() == null ? null : assignment.getTotalMarks().intValue();
            classMemberRepository.findByClassroomId(classroom.getId()).stream()
                    .filter(member -> member.getStatus() == com.studywork.enums.ClassMemberStatus.ACTIVE)
                    .map(com.studywork.entity.ClassMember::getStudent)
                    .forEach(student -> emailService.sendAssignmentPublishedEmail(student.getEmail(),
                            student.getFullName(), classroom.getClassName(), assignment.getTitle(), dueDate,
                            score, assignment.getDescription()));
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger(AssignmentService.class)
                    .warn("Unable to dispatch assignment notifications: {}", ex.getMessage());
        }
    }

    /** POST /api/v1/assignments/{id}/archive — owner; → ARCHIVED. */
    @Transactional
    public AssignmentResponse archiveAssignment(String email, UUID assignmentId) {
        User user = requireUser(email);
        Assignment assignment = requireAssignment(assignmentId);
        requireAssignmentOwner(user, assignment,
                "Only the classroom teacher can archive this assignment");

        if (assignment.getStatus() == AssignmentStatus.ARCHIVED) {
            throw new BusinessRuleException("Assignment is already archived");
        }
        assignment.setStatus(AssignmentStatus.ARCHIVED);
        Assignment saved = assignmentRepository.save(assignment);
        return AssignmentResponse.from(saved,
                attachmentRepository.findByAssignmentId(assignmentId));
    }

    /**
     * DELETE /api/v1/assignments/{id} — owner only. With submissions the
     * assignment is archived instead (history preserved); otherwise it is
     * removed together with attachments and dangling study-task links.
     */
    @Transactional
    public AssignmentResponse deleteAssignment(String email, UUID assignmentId) {
        User user = requireUser(email);
        Assignment assignment = requireAssignment(assignmentId);
        requireAssignmentOwner(user, assignment,
                "Only the classroom teacher can delete this assignment");

        if (submissionRepository.countByAssignmentId(assignmentId) > 0) {
            // Submissions exist → archive instead of delete.
            assignment.setStatus(AssignmentStatus.ARCHIVED);
            Assignment saved = assignmentRepository.save(assignment);
            return AssignmentResponse.from(saved,
                    attachmentRepository.findByAssignmentId(assignmentId));
        }

        // No submissions: remove dependent rows first (FK safety), then the
        // assignment itself.
        attachmentRepository.deleteByAssignmentId(assignmentId);
        for (StudyTask task : studyTaskRepository.findByAssignmentId(assignmentId)) {
            task.setAssignment(null);
            studyTaskRepository.save(task);
        }
        assignmentRepository.delete(assignment);

        AssignmentResponse response = AssignmentResponse.from(assignment, List.of());
        response.setStatus(AssignmentStatus.ARCHIVED.name());
        return response;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: email=" + email));
    }

    private Classroom requireClassroom(UUID classroomId) {
        return classroomRepository.findById(classroomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom not found: " + classroomId.toString()));
    }

    private Assignment requireAssignment(UUID assignmentId) {
        return assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + assignmentId.toString()));
    }

    private void requireRole(User user, Role expected, String message) {
        if (user.getRole() != expected) {
            throw new ForbiddenException(message);
        }
    }

    private void requireOwner(User user, Classroom classroom, String message) {
        if (classroom.getTeacher() == null
                || !user.getId().equals(classroom.getTeacher().getId())) {
            throw new ForbiddenException(message);
        }
    }

    private void requireAssignmentOwner(User user, Assignment assignment, String message) {
        requireRole(user, Role.TEACHER, message);
        if (assignment.getClassroom() == null) throw new ForbiddenException(message);
        requireOwner(user, assignment.getClassroom(), message);
        if (assignment.getTeacher() == null
                || !user.getId().equals(assignment.getTeacher().getId())) {
            throw new ForbiddenException(message);
        }
    }

    /** Owner teacher always passes; students need an ACTIVE membership. */
    private void requireClassroomAccess(User user, Classroom classroom, String message) {
        boolean owner = user.getRole() == Role.TEACHER && classroom.getTeacher() != null
                && user.getId().equals(classroom.getTeacher().getId());
        boolean enrolled = user.getRole() == Role.STUDENT
                && classMemberRepository.existsByClassroomAndStudentAndStatus(
                        classroom, user, com.studywork.enums.ClassMemberStatus.ACTIVE);
        if (!owner && !enrolled) {
            throw new ForbiddenException(message);
        }
    }

    /** Detail access: owner, or enrolled student for non-DRAFT (draft → 404). */
    private void requireAssignmentAccess(User user, Assignment assignment) {
        boolean owner = user.getRole() == Role.TEACHER && assignment.getTeacher() != null
                && assignment.getClassroom() != null && assignment.getClassroom().getTeacher() != null
                && user.getId().equals(assignment.getClassroom().getTeacher().getId())
                && user.getId().equals(assignment.getTeacher().getId());
        if (owner) {
            return;
        }
        Classroom classroom = assignment.getClassroom();
        boolean enrolled = user.getRole() == Role.STUDENT
                && classroom != null
                && classMemberRepository.existsByClassroomAndStudentAndStatus(
                        classroom, user, com.studywork.enums.ClassMemberStatus.ACTIVE);
        if (!enrolled) {
            throw new ForbiddenException(
                    "You do not have access to this assignment");
        }
        if (assignment.getStatus() == AssignmentStatus.DRAFT) {
            // Hidden from students — do not leak existence.
            throw new ResourceNotFoundException("Assignment not found: " + assignment.getId().toString());
        }
    }

    private List<UUID> enrolledClassroomIds(User student) {
        return classMemberRepository.findByStudentId(student.getId()).stream()
                .filter(m -> m.getStatus() == com.studywork.enums.ClassMemberStatus.ACTIVE)
                .map(m -> m.getClassroom().getId())
                .toList();
    }

    private void validateMarks(BigDecimal totalMarks) {
        if (totalMarks == null || totalMarks.signum() <= 0) {
            throw new BadRequestException("Total marks must be greater than 0");
        }
    }

    private void validateFutureDueDate(LocalDateTime dueDate) {
        if (dueDate == null) {
            throw new BadRequestException("Due date is required");
        }
        if (!dueDate.isAfter(LocalDateTime.now())) {
            throw new BadRequestException("Due date must be in the future");
        }
    }
}
