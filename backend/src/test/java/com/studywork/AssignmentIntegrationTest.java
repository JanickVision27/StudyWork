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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 22 — assignment integration: teacher creates → publishes → student
 * views; drafts hidden from students; students cannot modify.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssignmentIntegrationTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";
    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    @Autowired
    private MockMvc mockMvc;

    private String teacherToken;
    private String otherTeacherToken;
    private String studentToken;
    private String classroomId;
    private String publishedId;
    private String draftId;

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

    private String createAssignment(String title) throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":60,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().plusDays(4).format(ISO)
                                + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    @BeforeEach
    void setUp() throws Exception {
        teacherToken = register("TEACHER", "Owner");
        otherTeacherToken = register("TEACHER", "Stranger");
        studentToken = register("STUDENT", "Reader");

        String room = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Assign Room\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        classroomId = JsonPath.parse(room).read("$.data.id", String.class);
        String joinCode = JsonPath.parse(room).read("$.data.joinCode", String.class);
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        publishedId = createAssignment("Published Essay");
        draftId = createAssignment("Secret Draft");
        mockMvc.perform(post("/api/v1/assignments/" + publishedId + "/publish")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());
    }

    @Test
    void teacherCreatesPublishesAndStudentViews() throws Exception {
        // teacher sees BOTH assignments (own list)
        String teacherList = mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(teacherList, "$.data.content[*].id"))
                .contains(publishedId, draftId);

        // student sees ONLY the published one
        String studentList = mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        List<String> studentIds = JsonPath.read(studentList, "$.data.content[*].id");
        assertThat(studentIds).containsExactly(publishedId);

        // student reads the published assignment in full
        mockMvc.perform(get("/api/v1/assignments/" + publishedId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Published Essay"))
                .andExpect(jsonPath("$.data.totalMarks").value(60))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }

    @Test
    void studentCannotSeeDraftAssignment() throws Exception {
        mockMvc.perform(get("/api/v1/assignments/" + draftId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
        // classroom listing excludes drafts for students
        String list = mockMvc.perform(get(
                        "/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(list, "$.data.content[*].id"))
                .containsExactly(publishedId);
        // owner still sees the draft
        mockMvc.perform(get("/api/v1/assignments/" + draftId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    @Test
    void studentCannotModifyAssignments() throws Exception {
        mockMvc.perform(put("/api/v1/assignments/" + publishedId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hacked\",\"totalMarks\":100}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(post("/api/v1/assignments/" + draftId + "/publish")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/assignments/" + publishedId + "/archive")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/assignments/" + publishedId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // other teacher also cannot touch someone else's assignment
        mockMvc.perform(put("/api/v1/assignments/" + publishedId)
                        .header("Authorization", "Bearer " + otherTeacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"stolen\"}"))
                .andExpect(status().isForbidden());

        // values untouched
        mockMvc.perform(get("/api/v1/assignments/" + publishedId)
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Published Essay"))
                .andExpect(jsonPath("$.data.totalMarks").value(60));
    }

    @Test
    void invalidAssignmentInputIsRejected() throws Exception {
        // zero marks
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad\",\"totalMarks\":0,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().plusDays(1).format(ISO)
                                + "\"}"))
                .andExpect(status().isBadRequest());
        // past due date
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad\",\"totalMarks\":10,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().minusDays(1).format(ISO)
                                + "\"}"))
                .andExpect(status().isBadRequest());
        // student creating
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"totalMarks\":10,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().plusDays(1).format(ISO)
                                + "\"}"))
                .andExpect(status().isForbidden());
    }
}
