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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 22 — submission integration: submit → view → resubmit (attempt
 * history preserved), late detection, cross-student access blocked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SubmissionIntegrationTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";
    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Autowired
    private MockMvc mockMvc;

    private String teacherToken;
    private String studentAToken;
    private String studentBToken;
    private String assignmentId;
    private String pastDueAssignmentId;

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

    private String createPublishedAssignment(String title, String dueDate)
            throws Exception {
        String created = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":50,"
                                + "\"dueDate\":\"" + dueDate + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.parse(created).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());
        return id;
    }

    private String classroomId;

    @BeforeEach
    void setUp() throws Exception {
        teacherToken = register("TEACHER", "Sub Teacher");
        studentAToken = register("STUDENT", "Student A");
        studentBToken = register("STUDENT", "Student B");

        String room = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Sub Room\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        classroomId = JsonPath.parse(room).read("$.data.id", String.class);
        String joinCode = JsonPath.parse(room).read("$.data.joinCode", String.class);

        for (String token : new String[]{studentAToken, studentBToken}) {
            mockMvc.perform(post("/api/v1/classrooms/join")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"joinCode\":\"" + joinCode + "\"}"))
                    .andExpect(status().isOk());
        }

        assignmentId = createPublishedAssignment(
                "Submission Essay",
                LocalDateTime.now().plusDays(3).format(ISO));
        pastDueAssignmentId = null; // late flow uses a shortened due-date assignment
    }

    @Test
    void submitViewResubmitWorkflowPreservesAttempts() throws Exception {
        // 1. initial submit
        String first = mockMvc.perform(post(
                        "/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"first draft\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.attempts").value(1))
                .andReturn().getResponse().getContentAsString();
        String submissionId = JsonPath.parse(first).read("$.data.id", String.class);

        // 2. view own submission (my + by id)
        mockMvc.perform(get("/api/v1/submissions/my/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(submissionId))
                .andExpect(jsonPath("$.data.latestAttempt.textResponse")
                        .value("first draft"));
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk());

        // 3. resubmit → second attempt, first preserved
        mockMvc.perform(post("/api/v1/submissions/" + submissionId + "/resubmit")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"second draft\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attempts").value(2))
                .andExpect(jsonPath("$.data.latestAttempt.textResponse")
                        .value("second draft"))
                .andExpect(jsonPath("$.data.latestAttempt.attemptNumber").value(2));

        String attempts = mockMvc.perform(get(
                        "/api/v1/submissions/" + submissionId + "/attempts")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].textResponse").value("first draft"))
                .andExpect(jsonPath("$.data[1].textResponse").value("second draft"))
                .andReturn().getResponse().getContentAsString();
        assertThat(attempts).doesNotContain("password");
    }

    @Test
    void lateSubmissionIsDetected() throws Exception {
        // assignment due one second from now; submit after it passes
        String soon = createPublishedAssignment(
                "Urgent Essay", LocalDateTime.now().plusSeconds(1).format(ISO));
        Thread.sleep(1_500); // past the due date

        mockMvc.perform(post("/api/v1/submissions/assignment/" + soon)
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"too late\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("LATE"));
    }

    @Test
    void crossStudentAccessIsBlocked() throws Exception {
        String created = mockMvc.perform(post(
                        "/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"private work\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String submissionId = JsonPath.parse(created).read("$.data.id", String.class);

        // student B cannot read, list attempts, or resubmit student A's work
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/v1/submissions/" + submissionId + "/attempts")
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/submissions/" + submissionId + "/resubmit")
                        .header("Authorization", "Bearer " + studentBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"overwrite\"}"))
                .andExpect(status().isNotFound());

        // teacher of the classroom CAN read it
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentName").value("Student A"));
        // and the teacher can list all submissions for the assignment
        mockMvc.perform(get("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void unenrolledStudentCannotSubmit() throws Exception {
        String outsider = register("STUDENT", "Outsider");
        mockMvc.perform(post("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + outsider)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"sneaky\"}"))
                .andExpect(status().isForbidden());
    }
}
