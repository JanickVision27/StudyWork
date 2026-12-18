package com.studywork;

import com.studywork.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 10 — Classroom API gate tests: server-side unique join codes,
 * ownership checks, role restrictions, join validation and delete semantics.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClassroomApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository users;

    private record Auth(String token, String email) {
    }

    private Auth teacher;
    private Auth otherTeacher;
    private Auth student;
    private String joinCode;
    private UUID classroomId;

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@studywork.test";
    }

    private Auth register(String role, String name) throws Exception {
        var account = TestAccountSupport.register(mockMvc, users, role, name);
        return new Auth(account.token(), account.email());
    }

    private String createClassroom(Auth owner, String name) throws Exception {
        String response = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Mathematics\",\"className\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.joinCode");
    }

    @BeforeEach
    void setup() throws Exception {
        teacher = register("TEACHER", "T One");
        otherTeacher = register("TEACHER", "T Two");
        student = register("STUDENT", "S One");
        joinCode = createClassroom(teacher, "Algebra 101");
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        classroomId = UUID.fromString(
                JsonPath.parse(list).read("$.data[0].id", String.class));
    }

    // ---------- creation & join codes ----------

    @Test
    void studentCannotCreateClassroom() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Mathematics\",\"className\":\"Hack\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void teacherCreatesClassroomWithServerGeneratedUniqueJoinCode() throws Exception {
        String response = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Science\",\"className\":\"Chemistry\",\"description\":\"Lab\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.className").value("Chemistry"))
                .andExpect(jsonPath("$.data.subject").value("Science"))
                .andExpect(jsonPath("$.data.teacherName").value("T One"))
                .andExpect(jsonPath("$.data.memberCount").value(0))
                .andExpect(jsonPath("$.data.isActive").value(true))
                .andReturn().getResponse().getContentAsString();

        String code = JsonPath.parse(response).read("$.data.joinCode");
        org.assertj.core.api.Assertions.assertThat(code)
                .matches("SCIENCE-[A-HJ-KM-NP-Z2-9]{6}");
    }

    @Test
    void classroomCreationRequiresSubject() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Missing subject\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void joinCodesAreUniqueAcrossClassrooms() throws Exception {
        java.util.Set<String> codes = new java.util.HashSet<>();
        codes.add(joinCode);
        for (int i = 0; i < 8; i++) {
            codes.add(createClassroom(teacher, "Class " + i));
        }
        // 9 codes generated, all distinct
        org.assertj.core.api.Assertions.assertThat(codes).hasSize(9);
    }

    // ---------- joining ----------

    @Test
    void studentJoinsClassroomWithValidCode() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberCount").value(1));
    }

    @Test
    void invalidJoinCodeReturnsMeaningful404() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"ZZZZZZZ\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("Invalid join code")));
    }

    @Test
    void duplicateJoinReturns409() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void teacherCannotJoinAsStudent() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void joinIntoInactiveClassroomRejected() throws Exception {
        mockMvc.perform(put("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("not accepting")));
    }

    // ---------- ownership ----------

    @Test
    void nonOwnerTeacherCannotUpdateOrDeleteClassroom() throws Exception {
        mockMvc.perform(put("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + otherTeacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Mathematics\",\"className\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + otherTeacher.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCannotUpdateOrDeleteClassroom() throws Exception {
        mockMvc.perform(put("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Mathematics\",\"className\":\"Mine now\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerUpdatesClassroom() throws Exception {
        mockMvc.perform(put("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Mathematics\",\"className\":\"Algebra 101 - A\",\"description\":\"section A\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.className").value("Algebra 101 - A"))
                .andExpect(jsonPath("$.data.description").value("section A"));
    }

    @Test
    void detailVisibleToOwnerAndEnrolledStudentButNotToOutsiders() throws Exception {
        // enroll the student
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk());

        Auth outsider = register("STUDENT", "Outsider");
        mockMvc.perform(get("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + outsider.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void membersVisibleOnlyToOwnerTeacher() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        String members = mockMvc.perform(get("/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].email").value(student.email()))
                .andExpect(jsonPath("$.data[0].fullName").value("S One"))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<String>read(members, "$.data[0].studentId")).isNotBlank();

        mockMvc.perform(get("/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + otherTeacher.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerRemovesMember() throws Exception {
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        String members = mockMvc.perform(get("/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String memberId = JsonPath.parse(members).read("$.data[0].studentId");

        mockMvc.perform(delete("/api/v1/classrooms/" + classroomId + "/members/" + memberId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/classrooms/" + classroomId + "/members")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    // ---------- delete semantics ----------

    @Test
    void deleteWithoutAssignmentsHardDeletesClassroom() throws Exception {
        mockMvc.perform(delete("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false));

        mockMvc.perform(get("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteWithAssignmentsDeactivatesInstead() throws Exception {
        String due = java.time.LocalDateTime.now().plusDays(2).toString();
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"HW 1\",\"totalMarks\":10,"
                                + "\"dueDate\":\"" + due + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("deactivated")));

        // still exists (soft delete)
        mockMvc.perform(get("/api/v1/classrooms/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isActive").value(false));
    }
}
