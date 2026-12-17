package com.studywork.service;

import com.studywork.dto.request.CreateSubmissionRequest;
import com.studywork.dto.request.ResubmitRequest;
import com.studywork.dto.response.SubmissionResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.Submission;
import com.studywork.entity.SubmissionAttempt;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.Role;
import com.studywork.enums.SubmissionStatus;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.SubmissionAttemptRepository;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link SubmissionService} business logic.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SubmissionServiceTest {

    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private SubmissionAttemptRepository attemptRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private ClassMemberRepository classMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailService emailService;
    @Mock
    private NotificationService notificationService;

    private SubmissionService service;

    private User studentA;
    private User studentB;
    private User teacherA;
    private User teacherB;
    private Classroom roomA;
    private Assignment assignmentA;

    @BeforeEach
    void setUp() {
        service = new SubmissionService(submissionRepository, attemptRepository,
                assignmentRepository, classMemberRepository, userRepository,
                emailService, notificationService);

        studentA = user("a@study.test", Role.STUDENT);
        studentB = user("b@study.test", Role.STUDENT);
        teacherA = user("ta@study.test", Role.TEACHER);
        teacherB = user("tb@study.test", Role.TEACHER);

        roomA = new Classroom();
        roomA.setId(UUID.randomUUID());
        roomA.setTeacher(teacherA);
        roomA.setClassName("Room A");
        roomA.setJoinCode("AAAAAAA");
        roomA.setActive(true);

        assignmentA = new Assignment();
        assignmentA.setId(UUID.randomUUID());
        assignmentA.setClassroom(roomA);
        assignmentA.setTeacher(teacherA);
        assignmentA.setTitle("Essay");
        assignmentA.setStatus(AssignmentStatus.PUBLISHED);
        assignmentA.setTotalMarks(new BigDecimal("50"));
        assignmentA.setDueDate(LocalDateTime.now().plusDays(3));
        when(assignmentRepository.findById(assignmentA.getId()))
                .thenReturn(Optional.of(assignmentA));

        when(submissionRepository.save(any())).thenAnswer(inv -> {
            Submission s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(UUID.randomUUID());
            }
            return s;
        });
        when(attemptRepository.save(any())).thenAnswer(inv -> {
            SubmissionAttempt a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(UUID.randomUUID());
            }
            return a;
        });
        when(attemptRepository.findBySubmissionIdOrderByAttemptNumberDesc(any()))
                .thenReturn(List.of());
        when(submissionRepository.findByAssignmentIdAndStudentId(
                eq(assignmentA.getId()), any())).thenReturn(Optional.empty());
        when(classMemberRepository.existsByClassroomAndStudent(roomA, studentA))
                .thenReturn(true);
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

    private CreateSubmissionRequest submitRequest(String text) {
        CreateSubmissionRequest r = new CreateSubmissionRequest();
        r.setTextResponse(text);
        return r;
    }

    private Submission existingSubmission(User owner, SubmissionStatus status) {
        Submission s = new Submission();
        s.setId(UUID.randomUUID());
        s.setAssignment(assignmentA);
        s.setStudent(owner);
        s.setStatus(status);
        s.setSubmittedAt(LocalDateTime.now().minusHours(1));
        when(submissionRepository.findById(s.getId())).thenReturn(Optional.of(s));
        return s;
    }

    private SubmissionAttempt attempt(int number, String text) {
        SubmissionAttempt a = new SubmissionAttempt();
        a.setId(UUID.randomUUID());
        a.setAttemptNumber(number);
        a.setTextResponse(text);
        return a;
    }

    // ------------------------------------------------------------------

    @Test
    void studentSubmitsAssignmentCreatingFirstAttempt() {
        SubmissionResponse response = service.submitAssignment(
                "a@study.test", assignmentA.getId(), submitRequest("my answer"));

        verify(notificationService).notifyTeacherNewSubmission(studentA, assignmentA);
        verify(emailService).sendTeacherSubmissionEmail(teacherA.getEmail(), studentA.getFullName(),
                assignmentA.getTitle(), roomA.getClassName(), assignmentA.getId());
        ArgumentCaptor<Submission> subCaptor = ArgumentCaptor.forClass(Submission.class);
        verify(submissionRepository).save(subCaptor.capture());
        assertThat(subCaptor.getValue().getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
        assertThat(subCaptor.getValue().getStudent().getId()).isEqualTo(studentA.getId());

        ArgumentCaptor<SubmissionAttempt> attCaptor =
                ArgumentCaptor.forClass(SubmissionAttempt.class);
        verify(attemptRepository).save(attCaptor.capture());
        assertThat(attCaptor.getValue().getAttemptNumber()).isEqualTo(1);
        assertThat(attCaptor.getValue().getTextResponse()).isEqualTo("my answer");
        assertThat(response.getId()).isNotNull();
    }

    @Test
    void lateSubmissionIsIdentified() {
        assignmentA.setDueDate(LocalDateTime.now().minusHours(2)); // already past

        SubmissionResponse response = service.submitAssignment(
                "a@study.test", assignmentA.getId(), submitRequest("late work"));

        ArgumentCaptor<Submission> captor = ArgumentCaptor.forClass(Submission.class);
        verify(submissionRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(SubmissionStatus.LATE);
        assertThat(response.getStatus()).isEqualTo("LATE"); // response DTO status is a String
    }

    @Test
    void duplicateInitialSubmissionIsPrevented() {
        Submission existing = existingSubmission(studentA, SubmissionStatus.SUBMITTED);
        when(submissionRepository.findByAssignmentIdAndStudentId(
                assignmentA.getId(), studentA.getId()))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.submitAssignment(
                "a@study.test", assignmentA.getId(), submitRequest("again")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already submitted");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void resubmissionCreatesNewAttemptAndPreservesPrevious() {
        Submission submission = existingSubmission(studentA, SubmissionStatus.SUBMITTED);
        SubmissionAttempt first = attempt(1, "original answer");
        when(attemptRepository.findBySubmissionIdOrderByAttemptNumberDesc(
                submission.getId())).thenReturn(List.of(first));

        ResubmitRequest request = new ResubmitRequest();
        request.setTextResponse("second version");
        SubmissionResponse response = service.resubmit(
                "a@study.test", submission.getId(), request);

        ArgumentCaptor<SubmissionAttempt> captor =
                ArgumentCaptor.forClass(SubmissionAttempt.class);
        verify(attemptRepository, times(1)).save(captor.capture());
        SubmissionAttempt saved = captor.getValue();
        assertThat(saved.getAttemptNumber()).isEqualTo(2);
        assertThat(saved.getTextResponse()).isEqualTo("second version");
        // previous attempt untouched, still present exactly once
        assertThat(first.getTextResponse()).isEqualTo("original answer");
        assertThat(response.getId()).isEqualTo(submission.getId());
    }

    @Test
    void gradedSubmissionCannotBeResubmitted() {
        Submission submission = existingSubmission(studentA, SubmissionStatus.GRADED);
        ResubmitRequest request = new ResubmitRequest();
        request.setTextResponse("try again");

        assertThatThrownBy(() -> service.resubmit(
                "a@study.test", submission.getId(), request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("graded");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void studentCannotViewAnotherStudentsSubmission() {
        Submission submission = existingSubmission(studentA, SubmissionStatus.SUBMITTED);

        assertThatThrownBy(() -> service.getSubmissionById(
                "b@study.test", submission.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.resubmit("b@study.test", submission.getId(),
                request("overwrite")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void teacherCannotAccessOtherTeachersSubmissions() {
        Submission submission = existingSubmission(studentA, SubmissionStatus.SUBMITTED);

        // listing submissions of someone else's assignment → 403
        assertThatThrownBy(() -> service.getAssignmentSubmissions(
                "tb@study.test", assignmentA.getId()))
                .isInstanceOf(ForbiddenException.class);
        // direct read of a submission from another teacher's classroom → 404
        assertThatThrownBy(() -> service.getSubmissionById(
                "tb@study.test", submission.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        // own teacher succeeds
        assertThat(service.getAssignmentSubmissions("ta@study.test",
                assignmentA.getId())).isEmpty();
    }

    @Test
    void unenrolledStudentCannotSubmit() {
        when(classMemberRepository.existsByClassroomAndStudent(roomA, studentA))
                .thenReturn(false);

        assertThatThrownBy(() -> service.submitAssignment(
                "a@study.test", assignmentA.getId(), submitRequest("sneaky")))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("enrolled");
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void studentCannotSubmitToDraftAssignment() {
        assignmentA.setStatus(AssignmentStatus.DRAFT);
        assertThatThrownBy(() -> service.submitAssignment(
                "a@study.test", assignmentA.getId(), submitRequest("x")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not published");
    }

    private ResubmitRequest request(String text) {
        ResubmitRequest r = new ResubmitRequest();
        r.setTextResponse(text);
        return r;
    }
}
