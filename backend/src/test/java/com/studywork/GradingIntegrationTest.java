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
 * STEP 22 — grading integration: grade → student sees grade & feedback →
 * marks validation → submission status updates → role enforcement.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GradingIntegrationTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";
    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Autowired
    private MockMvc mockMvc;

    private String teacherToken;
    private String otherTeacherToken;
    private String studentToken;
    private String submissionId;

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
        teacherToken = register("TEACHER", "Grader");
        otherTeacherToken = register("TEACHER", "Other Grader");
        studentToken = register("STUDENT", "Graded Student");

        String room = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Grading Room\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String classroomId = JsonPath.parse(room).read("$.data.id", String.class);
        String joinCode = JsonPath.parse(room).read("$.data.joinCode", String.class);
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        String assignment = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Graded Essay\",\"totalMarks\":40,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().plusDays(2).format(ISO)
                                + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String assignmentId = JsonPath.parse(assignment).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/assignments/" + assignmentId + "/publish")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        String submission = mockMvc.perform(
                        post("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"my essay\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        submissionId = JsonPath.parse(submission).read("$.data.id", String.class);
    }

    @Test
    void gradeThenStudentSeesGradeAndSubmissionBecomesGraded() throws Exception {
        // teacher grades
        String graded = mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":35,\"comments\":\"Strong work\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.marksAwarded").value(35))
                .andExpect(jsonPath("$.data.comments").value("Strong work"))
                .andReturn().getResponse().getContentAsString();
        String feedbackId = JsonPath.parse(graded).read("$.data.id", String.class);

        // submission status updated to GRADED
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("GRADED"));

        // student reads the feedback
        mockMvc.perform(get("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.marksAwarded").value(35))
                .andExpect(jsonPath("$.data.comments").value("Strong work"));

        // teacher updates the grade in place
        mockMvc.perform(put("/api/v1/feedback/" + feedbackId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":38,\"comments\":\"Revised\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.marksAwarded").value(38));

    }

    @Test
    void marksValidationRejectsOutOfRangeValues() throws Exception {
        // exceeds total (40)
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":41,\"comments\":\"generous\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        // negative
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":-1,\"comments\":\"petty\"}"))
                .andExpect(status().isBadRequest());
        // nothing graded yet
        mockMvc.perform(get("/api/v1/submissions/" + submissionId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));
    }

    @Test
    void roleAndOwnershipRulesApplyToGrading() throws Exception {
        // student cannot grade
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40,\"comments\":\"free A\"}"))
                .andExpect(status().isForbidden());
        // other teacher (not classroom owner) cannot grade
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + otherTeacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40,\"comments\":\"x\"}"))
                .andExpect(status().isForbidden());

        // owner grades once, then duplicate grading is rejected
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":30,\"comments\":\"ok\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":31,\"comments\":\"again\"}"))
                .andExpect(status().isConflict());

        // student cannot modify the feedback either
        String feedback = mockMvc.perform(get("/api/v1/feedback/" + submissionId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String feedbackId = JsonPath.parse(feedback).read("$.data.id", String.class);
        mockMvc.perform(put("/api/v1/feedback/" + feedbackId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marksAwarded\":40,\"comments\":\"bumped\"}"))
                .andExpect(status().isForbidden());
    }
}
