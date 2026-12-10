package com.studywork;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 15 — Dashboard gate tests: correct database-derived statistics for
 * both roles, role isolation, and the overdue definition
 * (dueDate &lt; now AND no submission).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private record Auth(String token, String email) {
    }

    private Auth teacher;
    private Auth student;
    private Auth classmate;
    private UUID classroomId;
    private String joinCode;
    private String overdueAssignmentId;
    private String submittedAssignmentId;
    private String pendingAssignmentId;
    private String draftAssignmentId;

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@studywork.test";
    }

    private Auth register(String role, String name) throws Exception {
        String email = uniqueEmail();
        String body = """
                {"name":"%s","email":"%s","password":"password123","role":"%s"%s}
                """.formatted(name, email, role,
                "TEACHER".equals(role)
                        ? ",\"invitationCode\":\"" + TEACHER_CODE + "\"" : "");
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Auth(JsonPath.parse(response).read("$.data.token"), email);
    }

    private String createAssignment(String title, String dueDate, boolean publish)
            throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":50,"
                                + "\"dueDate\":\"" + dueDate + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.parse(response).read("$.data.id", String.class);
        if (publish) {
            mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                            .header("Authorization", "Bearer " + teacher.token()))
                    .andExpect(status().isOk());
        }
        return id;
    }

    @BeforeEach
    void setup() throws Exception {
        teacher = register("TEACHER", "T One");
        student = register("STUDENT", "S One");
        classmate = register("STUDENT", "S Classmate");

        String created = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Stats 101\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        joinCode = JsonPath.parse(created).read("$.data.joinCode", String.class);
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString();
        java.util.List<Object> ids = JsonPath.parse(list)
                .read("$.data[?(@.className == 'Stats 101')].id");
        classroomId = UUID.fromString((String) ids.get(0));

        for (Auth s : new Auth[]{student, classmate}) {
            mockMvc.perform(post("/api/v1/classrooms/join")
                            .header("Authorization", "Bearer " + s.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"joinCode\":\"" + joinCode + "\"}"))
                    .andExpect(status().isOk());
        }

        // Assignment A: due almost immediately → becomes overdue, never submitted
        overdueAssignmentId = createAssignment("Overdue quiz",
                LocalDateTime.now().plusSeconds(1).toString(), true);
        Thread.sleep(1300);

        // Assignment B: submitted by our student, later graded
        submittedAssignmentId = createAssignment("Lab writeup",
                LocalDateTime.now().plusDays(3).toString(), true);
        mockMvc.perform(post("/api/v1/submissions/assignment/" + submittedAssignmentId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"done\"}"))
                .andExpect(status().isCreated());

        // Assignment C: published, not submitted, due in the future
        pendingAssignmentId = createAssignment("Problem set",
                LocalDateTime.now().plusDays(4).toString(), true);

        // Draft: invisible to students, counted as draft for the teacher
        draftAssignmentId = createAssignment("Unreleased quiz",
                LocalDateTime.now().plusDays(6).toString(), false);

        // classmate also submits something (so the teacher has 2 submissions,
        // 1 pending review)
        mockMvc.perform(post("/api/v1/submissions/assignment/" + pendingAssignmentId)
                        .header("Authorization", "Bearer " + classmate.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"mine too\"}"))
                .andExpect(status().isCreated());

        // teacher grades the student's submission
        String submissions = mockMvc.perform(
                        get("/api/v1/submissions/assignment/" + submittedAssignmentId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String submissionId = JsonPath.parse(submissions).read("$.data[0].id", String.class);
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":45,\"comments\":\"solid work\"}"))
                .andExpect(status().isCreated());

        // 4 study tasks: 2 TODO, 1 COMPLETED, 1 CANCELLED
        for (String[] t : new String[][]{
                {"read notes", null}, {"do practice", null},
                {"old task", "COMPLETED"}, {"abandoned", "CANCELLED"}}) {
            String task = mockMvc.perform(post("/api/v1/study-tasks")
                            .header("Authorization", "Bearer " + student.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"" + t[0] + "\",\"estimatedHours\":1}"))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            if (t[1] != null) {
                String taskId = JsonPath.parse(task).read("$.data.id", String.class);
                mockMvc.perform(put("/api/v1/study-tasks/" + taskId + "/status")
                                .header("Authorization", "Bearer " + student.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"" + t[1] + "\"}"))
                        .andExpect(status().isOk());
            }
        }
    }

    // ---------- student dashboard ----------

    @Test
    void studentDashboardHasCorrectStatistics() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enrolledClassrooms").value(1))
                // 3 published (overdue, submitted, pending); draft excluded
                .andExpect(jsonPath("$.data.availablePublishedAssignments").value(3))
                .andExpect(jsonPath("$.data.submittedAssignments").value(1))
                .andExpect(jsonPath("$.data.pendingAssignments").value(1))
                // overdue = dueDate < now AND no submission
                .andExpect(jsonPath("$.data.overdueAssignments").value(1))
                .andExpect(jsonPath("$.data.totalStudyTasks").value(4))
                .andExpect(jsonPath("$.data.completedTasks").value(1))
                .andExpect(jsonPath("$.data.pendingTasks").value(2))
                .andExpect(jsonPath("$.data.taskCompletionPercentage").value(25.0));

        String body = mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // upcoming deadlines: only the pending future one (submitted/overdue excluded)
        java.util.List<String> titles = JsonPath.read(body,
                "$.data.upcomingDeadlines[*].assignmentTitle");
        org.assertj.core.api.Assertions.assertThat(titles)
                .containsExactly("Problem set");

        // recent grades + feedback from the graded submission
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(body,
                        "$.data.recentGrades[*].assignmentTitle"))
                .containsExactly("Lab writeup");
        java.util.List<?> marks = JsonPath.read(body,
                "$.data.recentGrades[*].marksAwarded");
        org.assertj.core.api.Assertions.assertThat(marks).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(((Number) marks.get(0)).doubleValue())
                .isEqualTo(45.0);
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(body,
                        "$.data.recentFeedback[*].comments"))
                .containsExactly("solid work");
    }

    @Test
    void studentDashboardForEnrolledOnlyCountsOwnClassrooms() throws Exception {
        // classmate: same classroom, but zero tasks/submissions of their own
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + classmate.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enrolledClassrooms").value(1))
                .andExpect(jsonPath("$.data.availablePublishedAssignments").value(3))
                .andExpect(jsonPath("$.data.submittedAssignments").value(1))
                .andExpect(jsonPath("$.data.overdueAssignments").value(1))
                .andExpect(jsonPath("$.data.totalStudyTasks").value(0))
                .andExpect(jsonPath("$.data.taskCompletionPercentage").value(0.0));
    }

    // ---------- teacher dashboard ----------

    @Test
    void teacherDashboardHasCorrectStatistics() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/teacher")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalClassrooms").value(1))
                .andExpect(jsonPath("$.data.totalEnrolledStudents").value(2))
                .andExpect(jsonPath("$.data.publishedAssignments").value(3))
                .andExpect(jsonPath("$.data.draftAssignments").value(1))
                // student submission (GRADED) + classmate submission (SUBMITTED)
                .andExpect(jsonPath("$.data.totalSubmissions").value(2))
                .andExpect(jsonPath("$.data.pendingSubmissions").value(1))
                // only the classmate's submission has no feedback
                .andExpect(jsonPath("$.data.pendingGrading").value(1));

        String body = mockMvc.perform(get("/api/v1/dashboard/teacher")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // recent assignments: latest 4 (all of them), newest first
        java.util.List<String> recent = JsonPath.read(body,
                "$.data.recentAssignments[*].title");
        org.assertj.core.api.Assertions.assertThat(recent)
                .containsExactly("Unreleased quiz", "Problem set",
                        "Lab writeup", "Overdue quiz");

        // upcoming deadlines: published + future (excludes overdue & draft)
        java.util.List<String> deadlines = JsonPath.read(body,
                "$.data.upcomingDeadlines[*].assignmentTitle");
        org.assertj.core.api.Assertions.assertThat(deadlines)
                .containsExactlyInAnyOrder("Lab writeup", "Problem set");

        // classroom progress: one room with 2 students, 2 submissions, 1 graded
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<String>read(body, "$.data.classroomProgress[0].className"))
                .isEqualTo("Stats 101");
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<Integer>read(body, "$.data.classroomProgress[0].enrolledStudents"))
                .isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<Integer>read(body, "$.data.classroomProgress[0].totalSubmissions"))
                .isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<Integer>read(body, "$.data.classroomProgress[0].gradedSubmissions"))
                .isEqualTo(1);
    }

    // ---------- role isolation ----------

    @Test
    void dashboardsAreRoleScoped() throws Exception {
        // student cannot use the teacher dashboard
        mockMvc.perform(get("/api/v1/dashboard/teacher")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isForbidden());
        // teacher cannot use the student dashboard
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isForbidden());
        // anonymous → 401
        mockMvc.perform(get("/api/v1/dashboard/student"))
                .andExpect(status().isUnauthorized());
    }
}
