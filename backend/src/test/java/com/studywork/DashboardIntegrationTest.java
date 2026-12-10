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
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 22 — dashboard integration: seeded classroom/assignments/submissions/
 * grades produce correct student and teacher statistics.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardIntegrationTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";
    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Autowired
    private MockMvc mockMvc;

    private String teacherToken;
    private String studentToken;

    private String register(String role, String name) throws Exception {
        String email = "user-" + UUID.randomUUID() + "@studywork.test";
        String body = """
                {"name":"%s","email":"%s","password":"password123","role":"%s"%s}
                """.formatted(name, email, role,
                "TEACHER".equals(role)
                        ? ",\"invitationCode\":\"" + TEACHER_CODE + "\"" : "");
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.token", String.class);
    }

    @BeforeEach
    void setUp() throws Exception {
        teacherToken = register("TEACHER", "Dash Teacher");
        studentToken = register("STUDENT", "Dash Student");

        String room = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Dash Room\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String classroomId = JsonPath.parse(room).read("$.data.id", String.class);
        String joinCode = JsonPath.parse(room).read("$.data.joinCode", String.class);
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        // assignment 1: published, future due, will be submitted + graded
        String a1 = createAssignment(classroomId, "Dashboard Essay",
                LocalDateTime.now().plusDays(3));
        // assignment 2: due a moment from now; by the time the dashboards are
        // read (end of setUp) it is past due and unsubmitted → overdue.
        // (CreateAssignmentRequest requires a FUTURE dueDate.)
        String a2 = createAssignment(classroomId, "Dashboard Overdue",
                LocalDateTime.now().plusSeconds(2));
        // a1: publish, submit, grade
        publish(a1);
        String submission = mockMvc.perform(
                        post("/api/v1/submissions/assignment/" + a1)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"answer\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String submissionId = JsonPath.parse(submission).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":37,\"comments\":\"nice\"}"))
                .andExpect(status().isCreated());
        // assignment 3: published, future due, NOT submitted → pending + deadline
        String a3 = createAssignment(classroomId, "Dashboard Pending",
                LocalDateTime.now().plusDays(2));
        // a2: publish only (student never submits → overdue)
        publish(a2);
        publish(a3);

        // two study tasks: one completed, one pending
        String t1 = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"done task\",\"estimatedHours\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String t1Id = JsonPath.parse(t1).read("$.data.id", String.class);
        mockMvc.perform(put("/api/v1/study-tasks/" + t1Id + "/status")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"open task\",\"estimatedHours\":2}"))
                .andExpect(status().isCreated());

        // let the 2-second due date of "Dashboard Overdue" lapse
        // (padding absorbs the second-truncation of the ISO formatter)
        Thread.sleep(2_500);
    }

    private String createAssignment(String classroomId, String title,
                                    LocalDateTime due) throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":50,"
                                + "\"dueDate\":\"" + due.format(ISO) + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    private void publish(String assignmentId) throws Exception {
        mockMvc.perform(post("/api/v1/assignments/" + assignmentId + "/publish")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());
    }

    @Test
    void studentDashboardShowsCorrectStatistics() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enrolledClassrooms").value(1))
                .andExpect(jsonPath("$.data.availablePublishedAssignments").value(3))
                .andExpect(jsonPath("$.data.submittedAssignments").value(1))
                .andExpect(jsonPath("$.data.overdueAssignments").value(1))
                .andExpect(jsonPath("$.data.pendingAssignments").value(1))
                .andExpect(jsonPath("$.data.totalStudyTasks").value(2))
                .andExpect(jsonPath("$.data.completedTasks").value(1))
                .andExpect(jsonPath("$.data.pendingTasks").value(1))
                .andExpect(jsonPath("$.data.taskCompletionPercentage").value(50.0))
                .andExpect(jsonPath("$.data.recentGrades.length()").value(1))
                .andExpect(jsonPath("$.data.recentGrades[0].assignmentTitle")
                        .value("Dashboard Essay"))
                .andExpect(jsonPath("$.data.recentFeedback[0].comments")
                        .value("nice"))
                .andExpect(jsonPath("$.data.upcomingDeadlines.length()").value(1))
                .andExpect(jsonPath("$.data.upcomingDeadlines[0].assignmentTitle")
                        .value("Dashboard Pending"));
    }

    @Test
    void teacherDashboardShowsCorrectStatistics() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/teacher")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalClassrooms").value(1))
                .andExpect(jsonPath("$.data.totalEnrolledStudents").value(1))
                .andExpect(jsonPath("$.data.publishedAssignments").value(3))
                .andExpect(jsonPath("$.data.draftAssignments").value(0))
                .andExpect(jsonPath("$.data.totalSubmissions").value(1))
                .andExpect(jsonPath("$.data.pendingSubmissions").value(0)) // the only submission is GRADED
                .andExpect(jsonPath("$.data.pendingGrading").value(0))
                .andExpect(jsonPath("$.data.recentAssignments.length()").value(3))
                .andExpect(jsonPath("$.data.classroomProgress.length()").value(1))
                .andExpect(jsonPath("$.data.classroomProgress[0].enrolledStudents")
                        .value(1))
                .andExpect(jsonPath("$.data.classroomProgress[0].totalSubmissions")
                        .value(1))
                .andExpect(jsonPath("$.data.classroomProgress[0].gradedSubmissions")
                        .value(1));
    }

    @Test
    void dashboardsAreRoleScoped() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/teacher")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/student")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/student"))
                .andExpect(status().isUnauthorized());
    }
}
