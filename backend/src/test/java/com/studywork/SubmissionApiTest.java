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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 12 — Submission workflow gate tests: attempt numbering (first
 * submission = #1, resubmission appends #2 without overwriting), late
 * detection, enrollment/publish checks, and cross-student privacy.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SubmissionApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private record Auth(String token, String email) {
    }

    private Auth teacher;
    private Auth otherTeacher;
    private Auth student;
    private Auth classmate;
    private Auth outsider;
    private UUID classroomId;
    private String joinCode;
    private String publishedAssignmentId;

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

    private String createAssignment(String title, String dueDate) throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":50,"
                                + "\"dueDate\":\"" + dueDate + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    private void publish(String assignmentId) throws Exception {
        mockMvc.perform(post("/api/v1/assignments/" + assignmentId + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
    }

    private String submit(Auth who, String assignmentId, String json) throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + who.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    @BeforeEach
    void setup() throws Exception {
        teacher = register("TEACHER", "T One");
        otherTeacher = register("TEACHER", "T Two");
        student = register("STUDENT", "S One");
        classmate = register("STUDENT", "S Classmate");
        outsider = register("STUDENT", "S Outsider");

        String created = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Bio 101\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        joinCode = JsonPath.parse(created).read("$.data.joinCode", String.class);
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString();
        java.util.List<Object> roomIds = JsonPath.parse(list)
                .read("$.data[?(@.className == 'Bio 101')].id");
        classroomId = UUID.fromString((String) roomIds.get(0));

        for (Auth s : new Auth[]{student, classmate}) {
            mockMvc.perform(post("/api/v1/classrooms/join")
                            .header("Authorization", "Bearer " + s.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"joinCode\":\"" + joinCode + "\"}"))
                    .andExpect(status().isOk());
        }

        publishedAssignmentId = createAssignment("Lab report",
                LocalDateTime.now().plusDays(2).toString());
        publish(publishedAssignmentId);
    }

    // ---------- submit rules ----------

    @Test
    void draftAssignmentRejectsSubmissions() throws Exception {
        String draft = createAssignment("Draft only",
                LocalDateTime.now().plusDays(2).toString());
        mockMvc.perform(post("/api/v1/submissions/assignment/" + draft)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"hi\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("not published")));
    }

    @Test
    void archivedAssignmentRejectsSubmissions() throws Exception {
        String id = createAssignment("Soon archived",
                LocalDateTime.now().plusDays(2).toString());
        publish(id);
        mockMvc.perform(post("/api/v1/assignments/" + id + "/archive")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/submissions/assignment/" + id)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"too late\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("archived")));
    }

    @Test
    void nonEnrolledStudentCannotSubmit() throws Exception {
        mockMvc.perform(post("/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + outsider.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"sneaky\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void teacherCannotSubmit() throws Exception {
        mockMvc.perform(post("/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"teacher answer\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void emptySubmissionRejected() throws Exception {
        mockMvc.perform(post("/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("at least one")));
    }

    @Test
    void duplicateSubmissionRejected() throws Exception {
        submit(student, publishedAssignmentId, "{\"textResponse\":\"first\"}");
        mockMvc.perform(post("/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"again\"}"))
                .andExpect(status().isConflict());
    }

    // ---------- attempts ----------

    @Test
    void firstSubmissionCreatesAttemptOne() throws Exception {
        String submissionId = submit(student, publishedAssignmentId,
                "{\"textResponse\":\"my answer\",\"externalLink\":\"https://example.com/w\"}");

        String body = mockMvc.perform(get(
                        "/api/v1/submissions/my/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.attempts").value(1))
                .andExpect(jsonPath("$.data.latestAttempt.attemptNumber").value(1))
                .andExpect(jsonPath("$.data.latestAttempt.textResponse")
                        .value("my answer"))
                .andExpect(jsonPath("$.data.studentName").value("S One"))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(body, "$.data.id")).isEqualTo(submissionId);
    }

    @Test
    void resubmissionAppendsAttemptTwoWithoutOverwritingAttemptOne() throws Exception {
        String submissionId = submit(student, publishedAssignmentId,
                "{\"textResponse\":\"version one\"}");

        mockMvc.perform(post("/api/v1/submissions/" + submissionId + "/resubmit")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"version two\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attempts").value(2))
                .andExpect(jsonPath("$.data.latestAttempt.attemptNumber").value(2))
                .andExpect(jsonPath("$.data.latestAttempt.textResponse")
                        .value("version two"));

        // full history: attempt #1 keeps its original content
        String attempts = mockMvc.perform(
                        get("/api/v1/submissions/" + submissionId + "/attempts")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].attemptNumber").value(1))
                .andExpect(jsonPath("$.data[0].textResponse").value("version one"))
                .andExpect(jsonPath("$.data[1].attemptNumber").value(2))
                .andExpect(jsonPath("$.data[1].textResponse").value("version two"))
                .andReturn().getResponse().getContentAsString();
        assertThat(attempts).contains("version one").contains("version two");
    }

    @Test
    void resubmissionBlockedAfterGrading() throws Exception {
        String submissionId = submit(student, publishedAssignmentId,
                "{\"textResponse\":\"grade me\"}");
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40,\"comments\":\"good\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/submissions/" + submissionId + "/resubmit")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"one more try\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("graded")));
    }

    @Test
    void nonOwnerCannotResubmitOrReadSubmission() throws Exception {
        String submissionId = submit(student, publishedAssignmentId,
                "{\"textResponse\":\"private work\"}");

        mockMvc.perform(post("/api/v1/submissions/" + submissionId + "/resubmit")
                        .header("Authorization", "Bearer " + classmate.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"not mine\"}"))
                .andExpect(status().isNotFound());

        // other students cannot see the submission or its attempts
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + classmate.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/submissions/" + submissionId + "/attempts")
                        .header("Authorization", "Bearer " + classmate.token()))
                .andExpect(status().isNotFound());

        // owner and classroom teacher can
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
    }

    // ---------- late detection ----------

    @Test
    void lateSubmissionIsMarkedLate() throws Exception {
        // due date 1s in the future at creation (validation requires future)
        String dueAssignment = createAssignment("Speed run",
                LocalDateTime.now().plusSeconds(1).toString());
        publish(dueAssignment);

        Thread.sleep(1600); // let the due date pass

        submit(student, dueAssignment, "{\"textResponse\":\"after the bell\"}");
        mockMvc.perform(get("/api/v1/submissions/my/assignment/" + dueAssignment)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LATE"));
    }

    @Test
    void onTimeSubmissionIsMarkedSubmitted() throws Exception {
        submit(student, publishedAssignmentId, "{\"textResponse\":\"on time\"}");
        mockMvc.perform(get(
                        "/api/v1/submissions/my/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));
    }

    // ---------- teacher list ----------

    @Test
    void onlyOwnTeacherSeesAssignmentSubmissions() throws Exception {
        submit(student, publishedAssignmentId, "{\"textResponse\":\"mine\"}");

        String list = mockMvc.perform(get(
                        "/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].studentName").value("S One"))
                .andReturn().getResponse().getContentAsString();
        assertThat(list).contains("mine");

        mockMvc.perform(get(
                        "/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + otherTeacher.token()))
                .andExpect(status().isForbidden());

        // students cannot use the teacher listing at all
        mockMvc.perform(get(
                        "/api/v1/submissions/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMySubmissionWithoutSubmissionReturns404() throws Exception {
        mockMvc.perform(get(
                        "/api/v1/submissions/my/assignment/" + publishedAssignmentId)
                        .header("Authorization", "Bearer " + classmate.token()))
                .andExpect(status().isNotFound());
    }
}
