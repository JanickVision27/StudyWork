package com.studywork.service;

import com.studywork.dto.request.CreateFeedbackRequest;
import com.studywork.dto.request.UpdateFeedbackRequest;
import com.studywork.dto.response.FeedbackResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.Feedback;
import com.studywork.entity.Submission;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.Role;
import com.studywork.enums.SubmissionStatus;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.FeedbackRepository;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link FeedbackService} (grading) business logic.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FeedbackServiceTest {

    @Mock
    private FeedbackRepository feedbackRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private ClassroomRepository classroomRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailService emailService;
    @Mock private NotificationService notifications;

    private FeedbackService service;

    private User teacherOwner;
    private User teacherOther;
    private User student;
    private Submission submission;

    @BeforeEach
    void setUp() {
        service = new FeedbackService(feedbackRepository, submissionRepository,
                assignmentRepository, classroomRepository, userRepository,
                emailService, notifications);

        teacherOwner = user("owner@study.test", Role.TEACHER);
        teacherOther = user("other@study.test", Role.TEACHER);
        student = user("s@study.test", Role.STUDENT);

        Classroom room = new Classroom();
        room.setId(UUID.randomUUID());
        room.setTeacher(teacherOwner);
        room.setClassName("Room");
        room.setJoinCode("AAAAAAA");
        room.setActive(true);

        Assignment assignment = new Assignment();
        assignment.setId(UUID.randomUUID());
        assignment.setClassroom(room);
        assignment.setTeacher(teacherOwner);
        assignment.setTitle("Essay");
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        assignment.setTotalMarks(new BigDecimal("50"));
        assignment.setDueDate(LocalDateTime.now().plusDays(3));

        submission = new Submission();
        submission.setId(UUID.randomUUID());
        submission.setAssignment(assignment);
        submission.setStudent(student);
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setSubmittedAt(LocalDateTime.now().minusHours(1));
        when(submissionRepository.findById(submission.getId()))
                .thenReturn(Optional.of(submission));

        when(feedbackRepository.save(any())).thenAnswer(inv -> {
            Feedback f = inv.getArgument(0);
            if (f.getId() == null) {
                f.setId(UUID.randomUUID());
            }
            return f;
        });
        when(feedbackRepository.findBySubmissionId(submission.getId()))
                .thenReturn(Optional.empty());
        when(submissionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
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

    private CreateFeedbackRequest gradeRequest(String marks, String comments) {
        CreateFeedbackRequest r = new CreateFeedbackRequest();
        r.setMarksAwarded(new BigDecimal(marks));
        r.setComments(comments);
        return r;
    }

    // ------------------------------------------------------------------

    @Test
    void teacherGradesSubmissionAndStatusBecomesGraded() {
        FeedbackResponse response = service.gradeSubmission(
                "owner@study.test", submission.getId(),
                gradeRequest("42", "Well argued"));

        ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
        verify(feedbackRepository).save(captor.capture());
        Feedback saved = captor.getValue();
        assertThat(saved.getMarksAwarded()).isEqualByComparingTo("42");
        assertThat(saved.getComments()).isEqualTo("Well argued");
        assertThat(saved.getTeacher().getId()).isEqualTo(teacherOwner.getId());
        // submission status flips to GRADED in the same operation
        assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.GRADED);
        verify(submissionRepository).save(submission);
        assertThat(response.getMarksAwarded()).isEqualByComparingTo("42");
    }

    @Test
    void marksExceedingMaximumAreRejected() {
        assertThatThrownBy(() -> service.gradeSubmission(
                "owner@study.test", submission.getId(),
                gradeRequest("51", "too generous")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot exceed");
        assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
        verify(feedbackRepository, never()).save(any());
    }

    @Test
    void negativeMarksAreRejected() {
        assertThatThrownBy(() -> service.gradeSubmission(
                "owner@study.test", submission.getId(),
                gradeRequest("-1", "impossible")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("0 or greater");
        verify(feedbackRepository, never()).save(any());
    }

    @Test
    void studentCannotGrade() {
        assertThatThrownBy(() -> service.gradeSubmission(
                "s@study.test", submission.getId(), gradeRequest("50", "free A")))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("teachers");
        verify(feedbackRepository, never()).save(any());
        assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.SUBMITTED);
    }

    @Test
    void studentCannotModifyFeedback() {
        Feedback feedback = new Feedback();
        feedback.setId(UUID.randomUUID());
        feedback.setTeacher(teacherOwner);
        feedback.setSubmission(submission);
        when(feedbackRepository.findById(feedback.getId()))
                .thenReturn(Optional.of(feedback));

        UpdateFeedbackRequest update = new UpdateFeedbackRequest();
        update.setMarksAwarded(new BigDecimal("50"));
        update.setComments("changed by student");

        assertThatThrownBy(() -> service.updateFeedback(
                "s@study.test", feedback.getId(), update))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("teachers");
        assertThat(feedback.getMarksAwarded()).isNull(); // untouched
    }

    @Test
    void otherTeacherCannotModifyFeedback() {
        Feedback feedback = new Feedback();
        feedback.setId(UUID.randomUUID());
        feedback.setTeacher(teacherOwner); // created by owner
        feedback.setSubmission(submission);
        feedback.setMarksAwarded(new BigDecimal("30"));
        when(feedbackRepository.findById(feedback.getId()))
                .thenReturn(Optional.of(feedback));

        UpdateFeedbackRequest update = new UpdateFeedbackRequest();
        update.setMarksAwarded(new BigDecimal("50"));
        update.setComments("bumped");

        assertThatThrownBy(() -> service.updateFeedback(
                "other@study.test", feedback.getId(), update))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("created this feedback");
        assertThat(feedback.getMarksAwarded()).isEqualByComparingTo("30"); // untouched
    }

    @Test
    void nonClassroomTeacherCannotGradeThisSubmission() {
        assertThatThrownBy(() -> service.gradeSubmission(
                "other@study.test", submission.getId(), gradeRequest("40", "x")))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("classroom teacher");
        verify(feedbackRepository, never()).save(any());
    }

    @Test
    void duplicateGradeIsPrevented() {
        when(feedbackRepository.findBySubmissionId(submission.getId()))
                .thenReturn(Optional.of(new Feedback()));

        assertThatThrownBy(() -> service.gradeSubmission(
                "owner@study.test", submission.getId(),
                gradeRequest("40", "again")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already been graded");
    }

    @Test
    void bothInitialAndRevisedMarksNotifyOnlyTheSubmittingStudent() {
        var response = service.gradeSubmission(teacherOwner.getEmail(), submission.getId(),
                gradeRequest("42", "First"));
        verify(notifications).notifyStudentGrade(student, submission.getAssignment(), "42", false);
        verify(emailService).sendGradePublishedEmail(student.getEmail(), student.getFullName(),
                "Essay", "Room", new BigDecimal("42"), new BigDecimal("50"), "First", false);
        Feedback feedback = new Feedback();
        feedback.setId(response.getId());
        feedback.setTeacher(teacherOwner);
        feedback.setSubmission(submission);
        feedback.setMarksAwarded(new BigDecimal("42"));
        when(feedbackRepository.findById(feedback.getId())).thenReturn(Optional.of(feedback));
        var update = new UpdateFeedbackRequest();
        update.setMarksAwarded(new BigDecimal("44.5"));
        update.setComments("Revised");
        service.updateFeedback(teacherOwner.getEmail(), feedback.getId(), update);
        verify(notifications).notifyStudentGrade(student, submission.getAssignment(), "44.5", true);
        verify(emailService).sendGradePublishedEmail(student.getEmail(), student.getFullName(),
                "Essay", "Room", new BigDecimal("44.5"), new BigDecimal("50"), "Revised", true);
    }
}
