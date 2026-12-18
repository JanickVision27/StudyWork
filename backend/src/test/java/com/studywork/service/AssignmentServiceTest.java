package com.studywork.service;

import com.studywork.dto.request.CreateAssignmentRequest;
import com.studywork.dto.request.UpdateAssignmentRequest;
import com.studywork.dto.response.AssignmentResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link AssignmentService} business logic.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssignmentServiceTest {

    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private AssignmentAttachmentRepository attachmentRepository;
    @Mock
    private ClassroomRepository classroomRepository;
    @Mock
    private ClassMemberRepository classMemberRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private StudyTaskRepository studyTaskRepository;
    @Mock
    private UserRepository userRepository;

    private AssignmentService service;

    private User teacherA;
    private User teacherB;
    private User student;
    private Classroom roomA;
    private Classroom roomB;

    @BeforeEach
    void setUp() {
        service = new AssignmentService(assignmentRepository, attachmentRepository,
                classroomRepository, classMemberRepository, submissionRepository,
                studyTaskRepository, userRepository);

        teacherA = user("a@study.test", Role.TEACHER);
        teacherB = user("b@study.test", Role.TEACHER);
        student = user("s@study.test", Role.STUDENT);
        roomA = room(teacherA);
        roomB = room(teacherB);

        when(assignmentRepository.save(any())).thenAnswer(inv -> {
            Assignment a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(UUID.randomUUID());
            }
            return a;
        });
        when(attachmentRepository.findByAssignmentId(any())).thenReturn(List.of());
    }

    private User user(String email, Role role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setEmail(email);
        u.setFullName(email);
        u.setRole(role);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private Classroom room(User owner) {
        Classroom c = new Classroom();
        c.setId(UUID.randomUUID());
        c.setTeacher(owner);
        c.setClassName("Room");
        c.setJoinCode("ABCDEFG");
        c.setActive(true);
        when(classroomRepository.findById(c.getId())).thenReturn(Optional.of(c));
        return c;
    }

    private Assignment assignment(Classroom room, User owner, AssignmentStatus status) {
        Assignment a = new Assignment();
        a.setId(UUID.randomUUID());
        a.setClassroom(room);
        a.setTeacher(owner);
        a.setTitle("Essay");
        a.setStatus(status);
        a.setTotalMarks(new BigDecimal("50"));
        a.setDueDate(LocalDateTime.now().plusDays(3));
        a.setCreatedAt(LocalDateTime.now().minusHours(1));
        when(assignmentRepository.findById(a.getId())).thenReturn(Optional.of(a));
        return a;
    }

    private CreateAssignmentRequest createRequest(BigDecimal marks, LocalDateTime due) {
        CreateAssignmentRequest r = new CreateAssignmentRequest();
        r.setTitle("Essay");
        r.setTotalMarks(marks);
        r.setDueDate(due);
        return r;
    }

    // ------------------------------------------------------------------

    @Test
    void teacherCreatesAssignmentAsDraft() {
        AssignmentResponse response = service.createAssignment(
                "a@study.test", roomA.getId(),
                createRequest(new BigDecimal("50"), LocalDateTime.now().plusDays(3)));

        ArgumentCaptor<Assignment> captor = ArgumentCaptor.forClass(Assignment.class);
        verify(assignmentRepository).save(captor.capture());
        Assignment saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(AssignmentStatus.DRAFT);
        assertThat(saved.getClassroom().getId()).isEqualTo(roomA.getId());
        assertThat(saved.getTeacher().getId()).isEqualTo(teacherA.getId());
        assertThat(response.getTitle()).isEqualTo("Essay");
    }

    @Test
    void teacherCannotCreateAssignmentInForeignClassroom() {
        assertThatThrownBy(() -> service.createAssignment(
                "b@study.test", roomA.getId(),
                createRequest(new BigDecimal("50"), LocalDateTime.now().plusDays(3))))
                .isInstanceOf(ForbiddenException.class);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void studentCannotCreateAssignment() {
        assertThatThrownBy(() -> service.createAssignment(
                "s@study.test", roomA.getId(),
                createRequest(new BigDecimal("50"), LocalDateTime.now().plusDays(3))))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void teacherPublishesDraftAssignment() {
        Assignment draft = assignment(roomA, teacherA, AssignmentStatus.DRAFT);

        AssignmentResponse response = service.publishAssignment("a@study.test", draft.getId());

        assertThat(draft.getStatus()).isEqualTo(AssignmentStatus.PUBLISHED);
        verify(assignmentRepository).save(draft);
        assertThat(response.getStatus()).isEqualTo("PUBLISHED"); // response DTO status is a String
    }

    @Test
    void publishingNonDraftIsRejected() {
        Assignment published = assignment(roomA, teacherA, AssignmentStatus.PUBLISHED);
        assertThatThrownBy(() -> service.publishAssignment("a@study.test", published.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only draft");
    }

    @Test
    void enrolledStudentSeesPublishedAssignment() {
        Assignment published = assignment(roomA, teacherA, AssignmentStatus.PUBLISHED);
        when(classMemberRepository.existsByClassroomAndStudentAndStatus(
                roomA, student, com.studywork.enums.ClassMemberStatus.ACTIVE))
                .thenReturn(true);

        AssignmentResponse response = service.getAssignmentById("s@study.test", published.getId());
        assertThat(response.getTitle()).isEqualTo("Essay");
    }

    @Test
    void studentCannotSeeDraftAssignment() {
        Assignment draft = assignment(roomA, teacherA, AssignmentStatus.DRAFT);
        when(classMemberRepository.existsByClassroomAndStudentAndStatus(
                roomA, student, com.studywork.enums.ClassMemberStatus.ACTIVE))
                .thenReturn(true);

        // drafts are hidden — 404, no existence leak
        assertThatThrownBy(() -> service.getAssignmentById("s@study.test", draft.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void unenrolledStudentCannotSeePublishedAssignment() {
        Assignment published = assignment(roomA, teacherA, AssignmentStatus.PUBLISHED);
        when(classMemberRepository.existsByClassroomAndStudentAndStatus(
                roomA, student, com.studywork.enums.ClassMemberStatus.ACTIVE))
                .thenReturn(false);

        assertThatThrownBy(() -> service.getAssignmentById("s@study.test", published.getId()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void studentCannotModifyAssignment() {
        Assignment published = assignment(roomA, teacherA, AssignmentStatus.PUBLISHED);
        UpdateAssignmentRequest update = new UpdateAssignmentRequest();
        update.setTitle("Changed");

        assertThatThrownBy(() -> service.updateAssignment(
                "s@study.test", published.getId(), update))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.publishAssignment(
                "s@study.test", published.getId()))
                .isInstanceOf(ForbiddenException.class);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void unauthorizedTeacherCannotModifyAssignment() {
        Assignment published = assignment(roomA, teacherA, AssignmentStatus.PUBLISHED);
        UpdateAssignmentRequest update = new UpdateAssignmentRequest();
        update.setTitle("Changed");

        assertThatThrownBy(() -> service.updateAssignment(
                "b@study.test", published.getId(), update))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("classroom teacher");
        assertThatThrownBy(() -> service.publishAssignment(
                "b@study.test", published.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.archiveAssignment(
                "b@study.test", published.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.deleteAssignment(
                "b@study.test", published.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThat(published.getTitle()).isEqualTo("Essay"); // untouched
    }

    @Test
    void invalidTotalMarksIsRejected() {
        assertThatThrownBy(() -> service.createAssignment(
                "a@study.test", roomA.getId(),
                createRequest(BigDecimal.ZERO, LocalDateTime.now().plusDays(3))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Total marks");
        assertThatThrownBy(() -> service.createAssignment(
                "a@study.test", roomA.getId(),
                createRequest(new BigDecimal("-5"), LocalDateTime.now().plusDays(3))))
                .isInstanceOf(BadRequestException.class);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void pastDueDateIsRejected() {
        assertThatThrownBy(() -> service.createAssignment(
                "a@study.test", roomA.getId(),
                createRequest(new BigDecimal("50"), LocalDateTime.now().minusDays(1))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("future");
        assertThatThrownBy(() -> service.createAssignment(
                "a@study.test", roomA.getId(),
                createRequest(new BigDecimal("50"), null)))
                .isInstanceOf(BadRequestException.class);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void ownerCanEditAndDeleteWorkWithoutSubmissions() {
        Assignment draft = assignment(roomA, teacherA, AssignmentStatus.DRAFT);
        var update = new UpdateAssignmentRequest();
        update.setTitle("Revision");
        service.updateAssignment(teacherA.getEmail(), draft.getId(), update);
        assertThat(service.getAssignmentById(teacherA.getEmail(), draft.getId()).getTitle())
                .isEqualTo("Revision");
        service.deleteAssignment(teacherA.getEmail(), draft.getId());
        verify(assignmentRepository).delete(draft);
    }

    @Test
    void submissionsAndGradesAreKeptByArchivingInsteadOfDeleting() {
        Assignment work = assignment(roomA, teacherA, AssignmentStatus.PUBLISHED);
        when(submissionRepository.countByAssignmentId(work.getId())).thenReturn(1L);
        service.deleteAssignment(teacherA.getEmail(), work.getId());
        assertThat(work.getStatus()).isEqualTo(AssignmentStatus.ARCHIVED);
        verify(assignmentRepository, never()).delete(work);
        verify(attachmentRepository, never()).deleteByAssignmentId(work.getId());
        verify(submissionRepository).countByAssignmentId(work.getId());
        org.mockito.Mockito.verifyNoMoreInteractions(submissionRepository);
    }

    @Test
    void administratorCannotListPortalAssignments() {
        User admin = user("admin@study.test", Role.ADMIN);

        assertThatThrownBy(() -> service.getAssignments(
                admin.getEmail(), org.springframework.data.domain.Pageable.unpaged()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Administrators");
    }

    @Test
    void classroomOwnershipAndRoleAreRequiredEvenForStaleAssignmentOwners() {
        Assignment work = assignment(roomB, teacherA, AssignmentStatus.PUBLISHED);
        assertThatThrownBy(() -> service.deleteAssignment(teacherA.getEmail(), work.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getAssignmentById(teacherA.getEmail(), work.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.deleteAssignment(student.getEmail(), work.getId()))
                .isInstanceOf(ForbiddenException.class);
    }
}
