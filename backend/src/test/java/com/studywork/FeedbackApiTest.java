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
 * STEP 13 — Grading & feedback gate tests: marks validation against the
 * assignment maximum, submission status flip to GRADED, teacher-only
 * modification, student read access and the grading summary.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FeedbackApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private record Auth(String token, String email) {
    }

    private Auth teacher;
    private Auth otherTeacher;
    private Auth student;
    private Auth classmate;
    private UUID classroomId;
    private String joinCode;
    private String assignmentId;
    private String submissionId;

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

    @BeforeEach
    void setup() throws Exception {
        teacher = register("TEACHER", "T One");
        otherTeacher = register("TEACHER", "T Two");
        student = register("STUDENT", "S One");
        classmate = register("STUDENT", "S Classmate");

        String created = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"History 9\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        joinCode = JsonPath.parse(created).read("$.data.joinCode", String.class);
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString();
        java.util.List<Object> roomIds = JsonPath.parse(list)
                .read("$.data[?(@.className == 'History 9')].id");
        classroomId = UUID.fromString((String) roomIds.get(0));

        for (Auth s : new Auth[]{student, classmate}) {
            mockMvc.perform(post("/api/v1/classrooms/join")
                            .header("Authorization", "Bearer " + s.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"joinCode\":\"" + joinCode + "\"}"))
                    .andExpect(status().isOk());
        }

        String assignment = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Essay 1\",\"totalMarks\":50,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().plusDays(2) + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assignmentId = JsonPath.parse(assignment).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/assignments/" + assignmentId + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());

        String submission = mockMvc.perform(
                        post("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"my essay\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        submissionId = JsonPath.parse(submission).read("$.data.id", String.class);
    }

    // ---------- grading access ----------

    @Test
    void studentCannotGrade() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":10}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void otherTeacherCannotGradeThisClassroom() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + otherTeacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":10}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void gradingSetsSubmissionToGraded() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":45,\"comments\":\"well argued\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.marksAwarded").value(45))
                .andExpect(jsonPath("$.data.teacherName").value("T One"))
                .andExpect(jsonPath("$.data.comments").value("well argued"))
                .andExpect(jsonPath("$.data.submissionId").value(submissionId));

        // submission status flipped to GRADED (teacher view)
        mockMvc.perform(get("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("GRADED"));

        // …and the student sees it too
        mockMvc.perform(get("/api/v1/submissions/my/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("GRADED"));
    }

    // ---------- marks validation ----------

    @Test
    void marksAboveMaximumRejected() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":51}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("cannot exceed")));
    }

    @Test
    void negativeMarksRejected() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateGradeRejected() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":30}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":31}"))
                .andExpect(status().isConflict());
    }

    // ---------- updates ----------

    @Test
    void onlyOriginalTeacherUpdatesFeedback() throws Exception {
        String created = mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":30,\"comments\":\"v1\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String feedbackId = JsonPath.parse(created).read("$.data.id", String.class);

        mockMvc.perform(put("/api/v1/feedback/" + feedbackId)
                        .header("Authorization", "Bearer " + otherTeacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":49}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/feedback/" + feedbackId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":50}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/feedback/" + feedbackId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":60,\"comments\":\"v2\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/feedback/" + feedbackId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":42,\"comments\":\"v2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.marksAwarded").value(42))
                .andExpect(jsonPath("$.data.comments").value("v2"));
    }

    // ---------- student reads ----------

    @Test
    void studentReadsOwnFeedbackOnly() throws Exception {
        mockMvc.perform(get("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isNotFound()); // not graded yet

        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40,\"comments\":\"nice\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.marksAwarded").value(40));

        // another student of the same classroom gets 404
        mockMvc.perform(get("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + classmate.token()))
                .andExpect(status().isNotFound());

        // the classroom teacher can read it
        mockMvc.perform(get("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
    }

    // ---------- summary ----------

    @Test
    void gradingSummaryForOwnClassroomOnly() throws Exception {
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/feedback/summary?classroomId=" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.classroomId")
                        .value(classroomId.toString()))
                .andExpect(jsonPath("$.data.totalSubmissions").value(1))
                .andExpect(jsonPath("$.data.graded").value(1))
                .andExpect(jsonPath("$.data.pending").value(0))
                .andExpect(jsonPath("$.data.averageMarks").value(40.0));

        mockMvc.perform(get("/api/v1/feedback/summary?classroomId=" + classroomId)
                        .header("Authorization", "Bearer " + otherTeacher.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/feedback/summary?classroomId=" + classroomId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void ungradedClassroomSummaryShowsZeroAverage() throws Exception {
        mockMvc.perform(get("/api/v1/feedback/summary?classroomId=" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalSubmissions").value(1))
                .andExpect(jsonPath("$.data.graded").value(0))
                .andExpect(jsonPath("$.data.pending").value(1))
                .andExpect(jsonPath("$.data.averageMarks").value(0.0));
    }
}
