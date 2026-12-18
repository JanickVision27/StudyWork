package com.studywork.service;

import com.studywork.dto.request.CreateClassroomRequest;
import com.studywork.dto.request.JoinClassroomRequest;
import com.studywork.dto.request.UpdateClassroomRequest;
import com.studywork.dto.response.ClassMemberResponse;
import com.studywork.dto.response.ClassroomResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.User;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Classroom CRUD, joining and member management (STEP 10).
 *
 * <p>Access control:</p>
 * <ul>
 *   <li>only TEACHER accounts create/update/delete classrooms (students get
 *       403),</li>
 *   <li>only the owning teacher may modify a classroom or view/remove its
 *       members (other teachers get 403),</li>
 *   <li>students join with a code: unknown code → 404 with a meaningful
 *       message, inactive classroom → 422, duplicate enrolment → 409,</li>
 *   <li>detail view requires the caller to be the owner or an enrolled
 *       student (otherwise 403).</li>
 * </ul>
 *
 * <p>New join codes use a readable subject prefix, a dash, and six random
 * characters (for example {@code MATHS-7K2P9X}). The database uniqueness
 * constraint remains the final guard against duplicates. Legacy codes remain
 * valid, and editing a subject never changes an existing classroom's code.</p>
 */
@Service
public class ClassroomService {

    /** Unambiguous suffix alphabet (no 0, O, 1, I, L). */
    private static final char[] JOIN_CODE_ALPHABET =
            "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int JOIN_CODE_SUFFIX_LENGTH = 6;
    private static final int JOIN_CODE_PREFIX_MAX_LENGTH = 24;
    private static final int JOIN_CODE_MAX_ATTEMPTS = 100;

    private final ClassroomRepository classroomRepository;
    private final ClassMemberRepository classMemberRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final UserRepository userRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public ClassroomService(ClassroomRepository classroomRepository,
                            ClassMemberRepository classMemberRepository,
                            AssignmentRepository assignmentRepository,
                            SubmissionRepository submissionRepository,
                            UserRepository userRepository) {
        this.classroomRepository = classroomRepository;
        this.classMemberRepository = classMemberRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.userRepository = userRepository;
    }

    // ------------------------------------------------------------------
    // Classroom CRUD
    // ------------------------------------------------------------------

    /** POST /api/v1/classrooms — TEACHER only. */
    @Transactional
    public ClassroomResponse createClassroom(String email, CreateClassroomRequest request) {
        User teacher = requireUser(email);
        requireRole(teacher, Role.TEACHER, "Only teachers can create classrooms");

        if (request.getSubject() == null || request.getSubject().isBlank()) {
            throw new BadRequestException("Subject is required to create a recognizable join code");
        }
        String subject = request.getSubject().trim();
        Classroom classroom = new Classroom();
        classroom.setTeacher(teacher);
        classroom.setClassName(request.getClassName().trim());
        classroom.setSubject(subject);
        classroom.setDescription(request.getDescription());
        classroom.setJoinCode(generateUniqueJoinCode(subject));
        classroom.setActive(true);

        Classroom saved = classroomRepository.save(classroom);
        return ClassroomResponse.from(saved, 0);
    }

    /** GET /api/v1/classrooms — TEACHER: own; STUDENT: joined (ACTIVE). */
    @Transactional(readOnly = true)
    public List<ClassroomResponse> getClassrooms(String email) {
        User user = requireUser(email);
        if (user.getRole() == Role.ADMIN) {
            throw new ForbiddenException("Administrators cannot access portal classrooms");
        }

        List<Classroom> classrooms;
        if (user.getRole() == Role.TEACHER) {
            classrooms = classroomRepository.findByTeacherId(user.getId());
        } else {
            classrooms = classMemberRepository.findByStudentId(user.getId()).stream()
                    .filter(member -> member.getStatus() == ClassMemberStatus.ACTIVE)
                    .map(ClassMember::getClassroom)
                    .toList();
        }
        return classrooms.stream()
                .map(c -> ClassroomResponse.from(c, classMemberRepository.countByClassroom(c)))
                .toList();
    }

    /** GET /api/v1/classrooms/{id} — owner teacher or enrolled student. */
    @Transactional(readOnly = true)
    public ClassroomResponse getClassroomById(String email, UUID classroomId) {
        User user = requireUser(email);
        Classroom classroom = requireClassroom(classroomId);
        requireAccess(user, classroom,
                "You are not a member of this classroom");
        return ClassroomResponse.from(classroom,
                classMemberRepository.countByClassroom(classroom));
    }

    /** PUT /api/v1/classrooms/{id} — owner teacher only. */
    @Transactional
    public ClassroomResponse updateClassroom(String email, UUID classroomId,
                                             UpdateClassroomRequest request) {
        User user = requireUser(email);
        Classroom classroom = requireClassroom(classroomId);
        requireOwner(user, classroom, "Only the classroom teacher can update this classroom");

        if (request.getClassName() != null && !request.getClassName().isBlank()) {
            classroom.setClassName(request.getClassName().trim());
        }
        if (request.getSubject() != null) classroom.setSubject(request.getSubject().trim());
        if (request.getDescription() != null) {
            classroom.setDescription(request.getDescription());
        }
        if (request.getIsActive() != null) {
            classroom.setActive(request.getIsActive());
        }
        Classroom saved = classroomRepository.save(classroom);
        return ClassroomResponse.from(saved,
                classMemberRepository.countByClassroom(saved));
    }

    /**
     * DELETE /api/v1/classrooms/{id} — owner only. If the classroom has
     * assignments (which may carry submissions), it is deactivated instead of
     * deleted (soft delete keeps submission history intact). A classroom
     * without assignments is hard-deleted together with its memberships.
     */
    @Transactional
    public DeleteResult deleteClassroom(String email, UUID classroomId) {
        User user = requireUser(email);
        Classroom classroom = requireClassroom(classroomId);
        requireOwner(user, classroom, "Only the classroom teacher can delete this classroom");

        // Submissions always live under assignments (FK), so "has assignments
        // or submissions" reduces to "has assignments".
        List<Assignment> assignments = assignmentRepository.findByClassroomId(classroomId);
        boolean hasAssignmentsOrSubmissions = !assignments.isEmpty()
                || assignments.stream().anyMatch(this::hasSubmissions);

        if (hasAssignmentsOrSubmissions) {
            // Soft delete: deactivate instead of destroying submission data.
            classroom.setActive(false);
            Classroom saved = classroomRepository.save(classroom);
            return new DeleteResult(
                    "Classroom has assignments — deactivated instead of delete",
                    ClassroomResponse.from(saved,
                            classMemberRepository.countByClassroom(saved)));
        }

        // Hard delete: memberships first (FK), then the classroom itself.
        List<ClassMember> members = classMemberRepository.findByClassroomId(classroomId);
        classMemberRepository.deleteAll(members);
        classroomRepository.delete(classroom);

        ClassroomResponse response = ClassroomResponse.from(classroom, 0);
        response.setActive(false);
        return new DeleteResult("Classroom deleted", response);
    }

    /** Outcome of a delete: the message depends on soft vs hard delete. */
    public record DeleteResult(String message, ClassroomResponse data) {
    }

    // ------------------------------------------------------------------
    // Joining
    // ------------------------------------------------------------------

    /** POST /api/v1/classrooms/join — STUDENT only. */
    @Transactional
    public ClassroomResponse joinClassroom(String email, JoinClassroomRequest request) {
        User student = requireUser(email);
        requireRole(student, Role.STUDENT, "Only students can join classrooms");

        String code = request.getJoinCode().trim().toUpperCase(Locale.ROOT);
        Classroom classroom = classroomRepository.findByJoinCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invalid join code: no classroom matches '" + code + "'"));

        if (!classroom.isActive()) {
            throw new BusinessRuleException(
                    "This classroom is not accepting new members (inactive)");
        }
        if (classMemberRepository.existsByClassroomAndStudent(classroom, student)) {
            throw new DuplicateResourceException(
                    "You are already a member of this classroom");
        }

        ClassMember member = new ClassMember();
        member.setClassroom(classroom);
        member.setStudent(student);
        member.setStatus(ClassMemberStatus.ACTIVE);
        classMemberRepository.save(member);

        return ClassroomResponse.from(classroom,
                classMemberRepository.countByClassroom(classroom));
    }

    // ------------------------------------------------------------------
    // Members (owner only)
    // ------------------------------------------------------------------

    /** GET /api/v1/classrooms/{id}/members — owner teacher only. */
    @Transactional(readOnly = true)
    public List<ClassMemberResponse> getClassroomMembers(String email, UUID classroomId) {
        User user = requireUser(email);
        Classroom classroom = requireClassroom(classroomId);
        requireOwner(user, classroom,
                "Only the classroom teacher can view members");

        return classMemberRepository.findByClassroomId(classroomId).stream()
                .map(ClassMemberResponse::from)
                .toList();
    }

    /**
     * DELETE /api/v1/classrooms/{id}/members/{studentId} — owner only. The
     * member is identified by studentId because ClassMemberResponse exposes
     * the student, not the membership row (spec DTO contract).
     */
    @Transactional
    public void removeMember(String email, UUID classroomId, UUID studentId) {
        User user = requireUser(email);
        Classroom classroom = requireClassroom(classroomId);
        requireOwner(user, classroom,
                "Only the classroom teacher can remove members");

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Class member not found: " + studentId));
        ClassMember member = classMemberRepository
                .findByClassroomAndStudent(classroom, student)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Class member not found: " + studentId
                                + " is not a member of this classroom"));
        classMemberRepository.delete(member);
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

    private void requireAccess(User user, Classroom classroom, String message) {
        boolean owner = classroom.getTeacher() != null
                && user.getId().equals(classroom.getTeacher().getId());
        boolean enrolled = user.getRole() == Role.STUDENT
                && classMemberRepository.existsByClassroomAndStudent(classroom, user);
        if (!owner && !enrolled) {
            throw new ForbiddenException(message);
        }
    }

    private boolean hasSubmissions(Assignment assignment) {
        return submissionRepository.countByAssignmentId(assignment.getId()) > 0;
    }

    /** Generates a subject-readable, server-side unique join code. */
    private String generateUniqueJoinCode(String subject) {
        String prefix = joinCodePrefix(subject);
        for (int attempt = 0; attempt < JOIN_CODE_MAX_ATTEMPTS; attempt++) {
            StringBuilder suffix = new StringBuilder(JOIN_CODE_SUFFIX_LENGTH);
            for (int i = 0; i < JOIN_CODE_SUFFIX_LENGTH; i++) {
                suffix.append(JOIN_CODE_ALPHABET[secureRandom.nextInt(JOIN_CODE_ALPHABET.length)]);
            }
            String candidate = prefix + "-" + suffix;
            if (!classroomRepository.existsByJoinCode(candidate)) {
                return candidate;
            }
        }
        throw new BusinessRuleException(
                "Could not generate a unique join code, please retry");
    }

    /** Keeps the full normalized subject where practical, shortening only very long names. */
    static String joinCodePrefix(String subject) {
        String normalized = java.text.Normalizer.normalize(
                        subject == null ? "" : subject, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]", "");
        if (normalized.isEmpty()) normalized = "CLASS";
        return normalized.substring(0, Math.min(JOIN_CODE_PREFIX_MAX_LENGTH, normalized.length()));
    }
}
