package com.studywork.service;

import com.studywork.dto.response.ClassroomProgressResponse;
import com.studywork.dto.response.DashboardAssignmentInfo;
import com.studywork.dto.response.DashboardDeadlineResponse;
import com.studywork.dto.response.DashboardFeedbackResponse;
import com.studywork.dto.response.DashboardGradeResponse;
import com.studywork.dto.response.StudentDashboardResponse;
import com.studywork.dto.response.TeacherDashboardResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.StudyTask;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.enums.SubmissionStatus;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Student and teacher dashboards (STEP 15).
 *
 * <p>All statistics are calculated from the database — never by AI (spec
 * requirement). Time handling uses the server clock consistently (UTC-based
 * {@link LocalDateTime} storage; no client timezones are mixed in).</p>
 *
 * <p><b>No N+1:</b> each dashboard performs a fixed number of queries
 * (student: ≤5, teacher: ≤5) using grouped aggregate queries; everything
 * else is computed in memory. The query-count gate is asserted by
 * {@code DashboardQueryCountTest}.</p>
 *
 * <p><b>Overdue (student)</b> = {@code dueDate < now} AND no submission.
 * <b>pendingSubmissions (teacher)</b> = status SUBMITTED or LATE;
 * <b>pendingGrading</b> = submissions with no feedback record.</p>
 */
@Service
public class DashboardService {

    private static final int LIST_LIMIT = 5;

    private final UserRepository userRepository;
    private final ClassMemberRepository classMemberRepository;
    private final ClassroomRepository classroomRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final StudyTaskRepository studyTaskRepository;

    public DashboardService(UserRepository userRepository,
                            ClassMemberRepository classMemberRepository,
                            ClassroomRepository classroomRepository,
                            AssignmentRepository assignmentRepository,
                            SubmissionRepository submissionRepository,
                            StudyTaskRepository studyTaskRepository) {
        this.userRepository = userRepository;
        this.classMemberRepository = classMemberRepository;
        this.classroomRepository = classroomRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.studyTaskRepository = studyTaskRepository;
    }

    // ------------------------------------------------------------------
    // Student dashboard
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public StudentDashboardResponse getStudentDashboard(String email) {
        User student = requireUser(email);
        requireRole(student, Role.STUDENT, "Student dashboard requires a student account");
        LocalDateTime now = LocalDateTime.now();

        // Q1: enrolled classrooms (ACTIVE memberships)
        List<ClassMember> memberships = classMemberRepository.findByStudentId(student.getId());
        Set<UUID> enrolledClassroomIds = memberships.stream()
                .filter(m -> m.getStatus() == ClassMemberStatus.ACTIVE)
                .map(m -> m.getClassroom().getId())
                .collect(java.util.stream.Collectors.toSet());

        // Q2: published assignments of those classrooms
        List<Assignment> published = enrolledClassroomIds.isEmpty() ? List.of()
                : assignmentRepository.findByClassroomIdInAndStatus(
                        new ArrayList<>(enrolledClassroomIds), AssignmentStatus.PUBLISHED);

        // Q3: which of those assignments already have a submission
        // (projection — no entity hydration, no per-row side selects)
        List<UUID> publishedIds = published.stream().map(Assignment::getId).toList();
        Set<UUID> submittedAssignmentIds = publishedIds.isEmpty() ? Set.of()
                : new HashSet<>(submissionRepository.findSubmittedAssignmentIds(
                        student.getId(), publishedIds));

        // Q4: recent feedback tuples (title, marks, comments, createdAt)
        List<Object[]> feedbackRows =
                submissionRepository.findRecentFeedbackTuples(student.getId());

        // Q5: task status counts
        List<Object[]> taskCounts = studyTaskRepository.countGroupedByStatus(student.getId());

        // --- derive statistics in memory ---
        StudentDashboardResponse dash = new StudentDashboardResponse();
        dash.setEnrolledClassrooms(enrolledClassroomIds.size());
        dash.setAvailablePublishedAssignments(published.size());
        dash.setSubmittedAssignments(submittedAssignmentIds.size());

        int overdue = 0;
        int pending = 0;
        List<DashboardDeadlineResponse> deadlines = new ArrayList<>();
        for (Assignment a : published) {
            boolean hasSubmission = submittedAssignmentIds.contains(a.getId());
            boolean pastDue = a.getDueDate() != null && a.getDueDate().isBefore(now);
            if (!hasSubmission && pastDue) {
                overdue++;
            } else if (!hasSubmission) {
                pending++;
                if (a.getDueDate() != null && a.getDueDate().isAfter(now)) {
                    deadlines.add(new DashboardDeadlineResponse(
                            a.getTitle(), a.getDueDate()));
                }
            }
        }
        dash.setOverdueAssignments(overdue);
        dash.setPendingAssignments(pending);
        deadlines.sort(Comparator.comparing(DashboardDeadlineResponse::getDueDate));
        dash.setUpcomingDeadlines(deadlines.subList(0,
                Math.min(LIST_LIMIT, deadlines.size())));

        List<DashboardGradeResponse> grades = new ArrayList<>();
        List<DashboardFeedbackResponse> feedbacks = new ArrayList<>();
        for (Object[] row : feedbackRows) {
            String title = (String) row[0];
            BigDecimal marks = (BigDecimal) row[1];
            String comments = (String) row[2];
            if (grades.size() < LIST_LIMIT) {
                grades.add(new DashboardGradeResponse(title, marks));
            }
            if (feedbacks.size() < LIST_LIMIT) {
                feedbacks.add(new DashboardFeedbackResponse(title, comments));
            }
        }
        dash.setRecentGrades(grades);
        dash.setRecentFeedback(feedbacks);

        int total = 0;
        int completed = 0;
        int pendingTasks = 0;
        for (Object[] row : taskCounts) {
            StudyTaskStatus status = (StudyTaskStatus) row[0];
            long count = (Long) row[1];
            total += count;
            if (status == StudyTaskStatus.COMPLETED) {
                completed += count;
            } else if (status == StudyTaskStatus.TODO
                    || status == StudyTaskStatus.IN_PROGRESS) {
                pendingTasks += count;
            }
        }
        dash.setTotalStudyTasks(total);
        dash.setCompletedTasks(completed);
        dash.setPendingTasks(pendingTasks);
        dash.recalculateTaskPercentage();
        return dash;
    }

    // ------------------------------------------------------------------
    // Teacher dashboard
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public TeacherDashboardResponse getTeacherDashboard(String email) {
        User teacher = requireUser(email);
        requireRole(teacher, Role.TEACHER, "Teacher dashboard requires a teacher account");
        LocalDateTime now = LocalDateTime.now();

        // Q1: own classrooms
        List<Classroom> classrooms = classroomRepository.findByTeacherId(teacher.getId());
        List<UUID> classroomIds = classrooms.stream().map(Classroom::getId).toList();

        // Q2: grouped ACTIVE member counts
        Map<UUID, Long> memberCounts = new HashMap<>();
        if (!classroomIds.isEmpty()) {
            for (Object[] row : classMemberRepository.countByClassroomIdsAndStatus(
                    ClassMemberStatus.ACTIVE, classroomIds)) {
                memberCounts.put((UUID) row[0], (Long) row[1]);
            }
        }

        // Q3: own assignments (all classrooms)
        List<Assignment> assignments = assignmentRepository.findByTeacherId(teacher.getId());

        // Q4: submission status counts per classroom
        Map<UUID, Map<SubmissionStatus, Long>> statusCounts = new HashMap<>();
        long totalSubmissions = 0;
        long pendingSubmissions = 0;
        if (!classroomIds.isEmpty()) {
            for (Object[] row : submissionRepository
                    .countByClassroomIdsGroupedByStatus(classroomIds)) {
                UUID cid = (UUID) row[0];
                SubmissionStatus status = (SubmissionStatus) row[1];
                Long count = (Long) row[2];
                statusCounts.computeIfAbsent(cid, k -> new HashMap<>())
                        .put(status, count);
                totalSubmissions += count;
                if (status == SubmissionStatus.SUBMITTED
                        || status == SubmissionStatus.LATE) {
                    pendingSubmissions += count;
                }
            }
        }

        // Q5: submissions still missing feedback
        long pendingGrading = classroomIds.isEmpty() ? 0
                : submissionRepository.countWithoutFeedbackByClassroomIds(classroomIds);

        TeacherDashboardResponse dash = new TeacherDashboardResponse();
        dash.setTotalClassrooms(classrooms.size());
        dash.setTotalEnrolledStudents(memberCounts.values().stream()
                .mapToLong(Long::longValue).sum());

        int published = 0;
        int draft = 0;
        List<DashboardAssignmentInfo> recent = new ArrayList<>();
        List<DashboardDeadlineResponse> deadlines = new ArrayList<>();
        Map<UUID, String> classroomNames = new HashMap<>();
        classrooms.forEach(c -> classroomNames.put(c.getId(), c.getClassName()));

        for (Assignment a : assignments) {
            if (a.getStatus() == AssignmentStatus.PUBLISHED) {
                published++;
            } else if (a.getStatus() == AssignmentStatus.DRAFT) {
                draft++;
            }
            if (a.getStatus() == AssignmentStatus.PUBLISHED
                    && a.getDueDate() != null && a.getDueDate().isAfter(now)) {
                deadlines.add(new DashboardDeadlineResponse(
                        a.getTitle(), a.getDueDate()));
            }
        }
        dash.setPublishedAssignments(published);
        dash.setDraftAssignments(draft);

        assignments.stream()
                .sorted(Comparator.comparing(Assignment::getCreatedAt).reversed())
                .limit(LIST_LIMIT)
                .forEach(a -> recent.add(new DashboardAssignmentInfo(
                        a.getId(), a.getTitle(),
                        a.getStatus() != null ? a.getStatus().name() : null,
                        a.getDueDate(),
                        a.getClassroom() != null
                                ? classroomNames.get(a.getClassroom().getId()) : null)));
        dash.setRecentAssignments(recent);

        deadlines.sort(Comparator.comparing(DashboardDeadlineResponse::getDueDate));
        dash.setUpcomingDeadlines(deadlines.subList(0,
                Math.min(LIST_LIMIT, deadlines.size())));

        List<ClassroomProgressResponse> progress = new ArrayList<>();
        for (Classroom c : classrooms) {
            Map<SubmissionStatus, Long> counts =
                    statusCounts.getOrDefault(c.getId(), Map.of());
            long graded = counts.getOrDefault(SubmissionStatus.GRADED, 0L);
            long roomTotal = counts.values().stream().mapToLong(Long::longValue).sum();
            progress.add(new ClassroomProgressResponse(c.getId(), c.getClassName(),
                    memberCounts.getOrDefault(c.getId(), 0L), roomTotal, graded));
        }
        dash.setClassroomProgress(progress);
        dash.setTotalSubmissions(totalSubmissions);
        dash.setPendingSubmissions(pendingSubmissions);
        dash.setPendingGrading(pendingGrading);
        return dash;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: email=" + email));
    }

    private void requireRole(User user, Role expected, String message) {
        if (user.getRole() != expected) {
            throw new ForbiddenException(message);
        }
    }
}
