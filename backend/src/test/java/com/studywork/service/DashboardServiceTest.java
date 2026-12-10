package com.studywork.service;

import com.studywork.dto.response.ClassroomProgressResponse;
import com.studywork.dto.response.DashboardAssignmentInfo;
import com.studywork.dto.response.DashboardDeadlineResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.enums.SubmissionStatus;
import com.studywork.exception.ForbiddenException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link DashboardService} calculations.
 * All statistics are derived in the service from repository results
 * (the repositories themselves are query-tested by DashboardQueryCountTest).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ClassMemberRepository classMemberRepository;
    @Mock
    private ClassroomRepository classroomRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private StudyTaskRepository studyTaskRepository;

    private DashboardService service;
    private User student;
    private User teacher;

    @BeforeEach
    void setUp() {
        service = new DashboardService(userRepository, classMemberRepository,
                classroomRepository, assignmentRepository, submissionRepository,
                studyTaskRepository);
        student = user("s@study.test", Role.STUDENT);
        teacher = user("t@study.test", Role.TEACHER);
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

    private Classroom classroom(String name) {
        Classroom c = new Classroom();
        c.setId(UUID.randomUUID());
        c.setClassName(name);
        c.setJoinCode("AAAAAAA");
        c.setActive(true);
        return c;
    }

    private ClassMember member(Classroom room, ClassMemberStatus status) {
        ClassMember m = new ClassMember();
        m.setId(UUID.randomUUID());
        m.setClassroom(room);
        m.setStudent(student);
        m.setStatus(status);
        return m;
    }

    private Assignment assignment(Classroom room, AssignmentStatus status,
                                  LocalDateTime due, LocalDateTime createdAt) {
        Assignment a = new Assignment();
        a.setId(UUID.randomUUID());
        a.setClassroom(room);
        a.setTitle("A-" + status + "-" + due.getDayOfMonth());
        a.setStatus(status);
        a.setDueDate(due);
        a.setCreatedAt(createdAt);
        return a;
    }

    // ==================================================================
    // Student dashboard
    // ==================================================================

    @Test
    void studentDashboardCalculatesCountsOverdueAndPercentage() {
        Classroom c1 = classroom("Room 1");
        Classroom c2 = classroom("Room 2");
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of(
                member(c1, ClassMemberStatus.ACTIVE),
                member(c2, ClassMemberStatus.ACTIVE),
                member(classroom("left"), ClassMemberStatus.REMOVED)));

        LocalDateTime now = LocalDateTime.now();
        Assignment overdue = assignment(c1, AssignmentStatus.PUBLISHED,
                now.minusDays(1), now.minusDays(3));
        Assignment upcoming = assignment(c1, AssignmentStatus.PUBLISHED,
                now.plusDays(2), now.minusDays(2));
        Assignment submittedPast = assignment(c2, AssignmentStatus.PUBLISHED,
                now.minusDays(2), now.minusDays(4));
        Assignment submittedFuture = assignment(c2, AssignmentStatus.PUBLISHED,
                now.plusDays(5), now.minusDays(1));
        when(assignmentRepository.findByClassroomIdInAndStatus(
                anyList(), eq(AssignmentStatus.PUBLISHED)))
                .thenReturn(List.of(overdue, upcoming, submittedPast, submittedFuture));

        // only the two "submitted" assignments have submissions
        when(submissionRepository.findSubmittedAssignmentIds(
                eq(student.getId()), anyList()))
                .thenReturn(List.of(submittedPast.getId(), submittedFuture.getId()));

        when(submissionRepository.findRecentFeedbackTuples(student.getId()))
                .thenReturn(List.<Object[]>of(new Object[]{
                        "Essay 1", new BigDecimal("45.0"), "Great work", now}));

        when(studyTaskRepository.countGroupedByStatus(student.getId())).thenReturn(
                List.of(new Object[]{StudyTaskStatus.TODO, 2L},
                        new Object[]{StudyTaskStatus.IN_PROGRESS, 1L},
                        new Object[]{StudyTaskStatus.COMPLETED, 3L},
                        new Object[]{StudyTaskStatus.CANCELLED, 1L}));

        var dash = service.getStudentDashboard("s@study.test");

        assertThat(dash.getEnrolledClassrooms()).isEqualTo(2); // REMOVED filtered out
        assertThat(dash.getAvailablePublishedAssignments()).isEqualTo(4);
        assertThat(dash.getSubmittedAssignments()).isEqualTo(2);
        assertThat(dash.getOverdueAssignments()).isEqualTo(1); // past + no submission
        assertThat(dash.getPendingAssignments()).isEqualTo(1); // future + no submission
        assertThat(dash.getUpcomingDeadlines()).hasSize(1);
        assertThat(dash.getUpcomingDeadlines().get(0).getAssignmentTitle())
                .isEqualTo(upcoming.getTitle());
        assertThat(dash.getRecentGrades()).hasSize(1);
        assertThat(dash.getRecentGrades().get(0).getMarksAwarded())
                .isEqualByComparingTo("45.0");
        assertThat(dash.getRecentFeedback()).hasSize(1);
        assertThat(dash.getRecentFeedback().get(0).getAssignmentTitle())
                .isEqualTo("Essay 1");
        assertThat(dash.getTotalStudyTasks()).isEqualTo(7); // incl. cancelled
        assertThat(dash.getCompletedTasks()).isEqualTo(3);
        assertThat(dash.getPendingTasks()).isEqualTo(3); // TODO + IN_PROGRESS
        // 3/7 * 100 = 42.857… → 42.86 (HALF_UP)
        assertThat(dash.getTaskCompletionPercentage()).isEqualTo(42.86);
    }

    @Test
    void studentDashboardWithNoDataIsAllZeros() {
        when(classMemberRepository.findByStudentId(student.getId())).thenReturn(List.of());
        when(submissionRepository.findRecentFeedbackTuples(student.getId()))
                .thenReturn(List.of());
        when(studyTaskRepository.countGroupedByStatus(student.getId()))
                .thenReturn(List.of());

        var dash = service.getStudentDashboard("s@study.test");

        assertThat(dash.getEnrolledClassrooms()).isZero();
        assertThat(dash.getAvailablePublishedAssignments()).isZero();
        assertThat(dash.getSubmittedAssignments()).isZero();
        assertThat(dash.getOverdueAssignments()).isZero();
        assertThat(dash.getPendingAssignments()).isZero();
        assertThat(dash.getTotalStudyTasks()).isZero();
        assertThat(dash.getTaskCompletionPercentage()).isEqualTo(0.0);
    }

    @Test
    void studentDashboardRejectsTeacherAccount() {
        assertThatThrownBy(() -> service.getStudentDashboard("t@study.test"))
                .isInstanceOf(ForbiddenException.class);
    }

    // ==================================================================
    // Teacher dashboard
    // ==================================================================

    @Test
    void teacherDashboardCalculatesSubmissionsPendingGradingAndProgress() {
        Classroom c1 = classroom("Room 1");
        Classroom c2 = classroom("Room 2");
        when(classroomRepository.findByTeacherId(teacher.getId()))
                .thenReturn(List.of(c1, c2));
        when(classMemberRepository.countByClassroomIdsAndStatus(
                eq(ClassMemberStatus.ACTIVE), anyList())).thenReturn(List.of(
                new Object[]{c1.getId(), 5L},
                new Object[]{c2.getId(), 3L}));

        LocalDateTime now = LocalDateTime.now();
        Assignment pubFuture = assignment(c1, AssignmentStatus.PUBLISHED,
                now.plusDays(2), now.minusHours(1));
        Assignment draft = assignment(c1, AssignmentStatus.DRAFT,
                now.plusDays(4), now.minusHours(2));
        Assignment pubPast = assignment(c2, AssignmentStatus.PUBLISHED,
                now.minusDays(1), now.minusHours(3));
        when(assignmentRepository.findByTeacherId(teacher.getId()))
                .thenReturn(List.of(pubFuture, draft, pubPast));

        when(submissionRepository.countByClassroomIdsGroupedByStatus(anyList()))
                .thenReturn(List.of(
                        new Object[]{c1.getId(), SubmissionStatus.SUBMITTED, 2L},
                        new Object[]{c1.getId(), SubmissionStatus.GRADED, 3L},
                        new Object[]{c2.getId(), SubmissionStatus.LATE, 1L}));
        when(submissionRepository.countWithoutFeedbackByClassroomIds(anyList()))
                .thenReturn(4L);

        var dash = service.getTeacherDashboard("t@study.test");

        assertThat(dash.getTotalClassrooms()).isEqualTo(2);
        assertThat(dash.getTotalEnrolledStudents()).isEqualTo(8);
        assertThat(dash.getPublishedAssignments()).isEqualTo(2);
        assertThat(dash.getDraftAssignments()).isEqualTo(1);
        assertThat(dash.getTotalSubmissions()).isEqualTo(6);
        assertThat(dash.getPendingSubmissions()).isEqualTo(3); // SUBMITTED 2 + LATE 1
        assertThat(dash.getPendingGrading()).isEqualTo(4L);

        // only published + future due counts as an upcoming deadline
        assertThat(dash.getUpcomingDeadlines()).hasSize(1);
        assertThat(dash.getUpcomingDeadlines().get(0).getAssignmentTitle())
                .isEqualTo(pubFuture.getTitle());

        // recent assignments sorted by createdAt desc — newest first
        List<DashboardAssignmentInfo> recent = dash.getRecentAssignments();
        assertThat(recent).hasSize(3);
        assertThat(recent.get(0).getId()).isEqualTo(pubFuture.getId());
        assertThat(recent.get(0).getClassroomName()).isEqualTo("Room 1");

        List<ClassroomProgressResponse> progress = dash.getClassroomProgress();
        assertThat(progress).hasSize(2);
        ClassroomProgressResponse p1 = progress.get(0);
        assertThat(p1.getClassroomId()).isEqualTo(c1.getId());
        assertThat(p1.getEnrolledStudents()).isEqualTo(5);
        assertThat(p1.getTotalSubmissions()).isEqualTo(5); // 2 submitted + 3 graded
        assertThat(p1.getGradedSubmissions()).isEqualTo(3);
        ClassroomProgressResponse p2 = progress.get(1);
        assertThat(p2.getEnrolledStudents()).isEqualTo(3);
        assertThat(p2.getTotalSubmissions()).isEqualTo(1);
        assertThat(p2.getGradedSubmissions()).isZero();
    }

    @Test
    void teacherDashboardWithNoClassroomsIsAllZeros() {
        when(classroomRepository.findByTeacherId(teacher.getId())).thenReturn(List.of());
        when(assignmentRepository.findByTeacherId(teacher.getId())).thenReturn(List.of());

        var dash = service.getTeacherDashboard("t@study.test");

        assertThat(dash.getTotalClassrooms()).isZero();
        assertThat(dash.getTotalEnrolledStudents()).isZero();
        assertThat(dash.getPendingGrading()).isZero();
        assertThat(dash.getClassroomProgress()).isEmpty();
    }

    @Test
    void teacherDashboardRejectsStudentAccount() {
        assertThatThrownBy(() -> service.getTeacherDashboard("s@study.test"))
                .isInstanceOf(ForbiddenException.class);
    }
}
