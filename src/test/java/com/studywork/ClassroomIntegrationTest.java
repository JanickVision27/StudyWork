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
 * STEP 22 — classroom integration: teacher creates → student joins →
 * teacher views members; role and ownership violations (403).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClassroomIntegrationTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private String teacherToken;
    private String otherTeacherToken;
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

    private String createClassroom(String token, String name) throws Exception {
        String response = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    @BeforeEach
    void setUp() throws Exception {
        teacherToken = register("TEACHER", "Room Owner");
        otherTeacherToken = register("TEACHER", "Other Teacher");
        studentToken = register("STUDENT", "Joiner");
    }

    @Test
    void teacherCreatesStudentJoinsTeacherViewsMembers() throws Exception {
        // teacher creates the classroom and gets a join code
        String created = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Integration Room\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.joinCode").isNotEmpty())
                .andExpect(jsonPath("$.data.memberCount").value(0))
                .andReturn().getResponse().getContentAsString();
        String classroomId = JsonPath.parse(created).read("$.data.id", String.class);
        String joinCode = JsonPath.parse(created).read("$.data.joinCode", String.class);

        // student joins with the code
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(classroomId));

        // student sees the classroom in their list
        String studentList = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(studentList, "$.data[*].id");
        assertThat(ids).contains(classroomId);

        // teacher views members — sees the joined student
        String members = mockMvc.perform(get(
                        "/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        List<String> emails = JsonPath.read(members, "$.data[*].email");
        assertThat(emails).hasSize(1);
    }

    @Test
    void studentCannotCreateClassroom() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Nope\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void teacherCannotModifyAnotherTeachersClassroom() throws Exception {
        String classroomId = createClassroom(teacherToken, "Owner Room");

        mockMvc.perform(put("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + otherTeacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Stolen\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(delete("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + otherTeacherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + otherTeacherToken))
                .andExpect(status().isForbidden());

        // owner can still update
        mockMvc.perform(put("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Owner Room Renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.className")
                        .value("Owner Room Renamed"));
    }
}
