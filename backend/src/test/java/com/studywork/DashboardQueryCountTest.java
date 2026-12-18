package com.studywork;

import com.studywork.entity.Assignment;
import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.Feedback;
import com.studywork.entity.StudyTask;
import com.studywork.entity.Submission;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.enums.SubmissionStatus;
import com.studywork.service.DashboardService;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * STEP 15 completion gate — <b>No N+1</b>: with a deliberately large seed
 * (5 classrooms, 30 assignments, one submission each, 40 tasks) the
 * dashboards must still execute a bounded number of SQL statements.
 *
 * <p>Hibernate statement statistics are measured around a single service
 * call; an N+1 pattern (per-assignment or per-submission queries) would
 * produce 30+ statements and fail the bound.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties =
        "spring.jpa.properties.hibernate.generate_statistics=true")
class DashboardQueryCountTest {

    /** Generous but far below any N+1 signature (30+ would be needed). */
    private static final int MAX_STATEMENTS_PER_DASHBOARD = 12;

    @Autowired
    private DashboardService dashboardService;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private com.studywork.repository.UserRepository userRepository;
    @Autowired
    private com.studywork.repository.ClassroomRepository classroomRepository;
    @Autowired
    private com.studywork.repository.ClassMemberRepository classMemberRepository;
    @Autowired
    private com.studywork.repository.AssignmentRepository assignmentRepository;
    @Autowired
    private com.studywork.repository.SubmissionRepository submissionRepository;
    @Autowired
    private com.studywork.repository.FeedbackRepository feedbackRepository;
    @Autowired
    private com.studywork.repository.StudyTaskRepository studyTaskRepository;

    private String studentEmail;
    private String teacherEmail;

    @BeforeEach
    void seedLargeDataset() {
        // Only seed once per class context.
        if (userRepository.findByEmail("teacher-seed@studywork.test").isPresent()) {
            studentEmail = "student-seed@studywork.test";
            teacherEmail = "teacher-seed@studywork.test";
            return;
        }

        User teacher = new User();
        teacher.setFullName("Seed Teacher");
        teacher.setEmail("teacher-seed@studywork.test");
        teacher.setPassword("{noop}x");
        teacher.setRole(Role.TEACHER);
        teacher.setAccountStatus(AccountStatus.APPROVED);
        teacher.setEmailVerified(true);
        teacher = userRepository.save(teacher);

        User student = new User();
        student.setFullName("Seed Student");
        student.setEmail("student-seed@studywork.test");
        student.setPassword("{noop}x");
        student.setRole(Role.STUDENT);
        student.setAccountStatus(AccountStatus.APPROVED);
        student.setEmailVerified(true);
        student = userRepository.save(student);

        for (int c = 0; c < 5; c++) {
            Classroom classroom = new Classroom();
            classroom.setTeacher(teacher);
            classroom.setClassName("Room " + c);
            classroom.setSubject("Mathematics");
            classroom.setJoinCode("SEED" + c + "XYZ");
            classroom.setActive(true);
            classroom = classroomRepository.save(classroom);

            ClassMember member = new ClassMember();
            member.setClassroom(classroom);
            member.setStudent(student);
            member.setStatus(ClassMemberStatus.ACTIVE);
            classMemberRepository.save(member);

            for (int a = 0; a < 6; a++) {
                Assignment assignment = new Assignment();
                assignment.setClassroom(classroom);
                assignment.setTeacher(teacher);
                assignment.setTitle("Assignment " + c + "-" + a);
                assignment.setTotalMarks(BigDecimal.TEN);
                assignment.setDueDate(LocalDateTime.now().plusDays(a + 1));
                assignment.setStatus(a % 5 == 0 ? AssignmentStatus.DRAFT
                        : AssignmentStatus.PUBLISHED);
                assignment = assignmentRepository.save(assignment);

                if (assignment.getStatus() == AssignmentStatus.PUBLISHED) {
                    Submission submission = new Submission();
                    submission.setAssignment(assignment);
                    submission.setStudent(student);
                    submission.setStatus(SubmissionStatus.SUBMITTED);
                    submission.setSubmittedAt(LocalDateTime.now());
                    submission = submissionRepository.save(submission);

                    Feedback feedback = new Feedback();
                    feedback.setSubmission(submission);
                    feedback.setTeacher(teacher);
                    feedback.setMarksAwarded(BigDecimal.valueOf(7));
                    feedbackRepository.save(feedback);
                }
            }
        }

        for (int t = 0; t < 40; t++) {
            StudyTask task = new StudyTask();
            task.setStudent(student);
            task.setTitle("Task " + t);
            task.setPriority(StudyTaskPriority.MEDIUM);
            task.setStatus(t % 4 == 0 ? StudyTaskStatus.COMPLETED : StudyTaskStatus.TODO);
            task.setEstimatedHours(BigDecimal.ONE);
            studyTaskRepository.save(task);
        }

        studentEmail = student.getEmail();
        teacherEmail = teacher.getEmail();
    }

    private int measure(Runnable dashboardCall) {
        SessionFactory sessionFactory =
                entityManagerFactory.unwrap(SessionFactory.class);
        long before = sessionFactory.getStatistics().getPrepareStatementCount();
        dashboardCall.run();
        long after = sessionFactory.getStatistics().getPrepareStatementCount();
        return (int) (after - before);
    }

    @Test
    void studentDashboardUsesBoundedQueriesDespiteLargeDataset() {
        int statements = measure(() ->
                dashboardService.getStudentDashboard(studentEmail));
        assertThat(statements)
                .as("student dashboard statements with 5 classrooms / 30 assignments / 40 tasks")
                .isBetween(1, MAX_STATEMENTS_PER_DASHBOARD);
    }

    @Test
    void teacherDashboardUsesBoundedQueriesDespiteLargeDataset() {
        int statements = measure(() ->
                dashboardService.getTeacherDashboard(teacherEmail));
        assertThat(statements)
                .as("teacher dashboard statements with 5 classrooms / 30 assignments / 40 tasks")
                .isBetween(1, MAX_STATEMENTS_PER_DASHBOARD);
    }

    @Test
    void dashboardsAreCorrectOnTheLargeSeed() {
        var studentDash = dashboardService.getStudentDashboard(studentEmail);
        assertThat(studentDash.getEnrolledClassrooms()).isEqualTo(5);
        // 30 assignments total; per room a=0,5 are DRAFT → 10 drafts, 20 published
        assertThat(studentDash.getAvailablePublishedAssignments()).isEqualTo(20);
        assertThat(studentDash.getTotalStudyTasks()).isEqualTo(40);
        assertThat(studentDash.getCompletedTasks()).isEqualTo(10);
        assertThat(studentDash.getTaskCompletionPercentage()).isEqualTo(25.0);

        var teacherDash = dashboardService.getTeacherDashboard(teacherEmail);
        assertThat(teacherDash.getTotalClassrooms()).isEqualTo(5);
        assertThat(teacherDash.getPublishedAssignments()).isEqualTo(20);
        assertThat(teacherDash.getDraftAssignments()).isEqualTo(10);
        assertThat(teacherDash.getTotalSubmissions()).isEqualTo(20);
        // every seeded submission has feedback → nothing pending grading
        assertThat(teacherDash.getPendingGrading()).isZero();
        assertThat(teacherDash.getClassroomProgress()).hasSize(5);
        assertThat(teacherDash.getClassroomProgress().get(0)
                .getTotalSubmissions()).isEqualTo(4);
    }

    @SuppressWarnings("unused")
    private static UUID unusedIdAnchor() {
        return UUID.randomUUID();
    }
}
