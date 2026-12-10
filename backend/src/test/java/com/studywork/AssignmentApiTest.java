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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 11 — Assignment API gate tests: draft invisibility for students,
 * role-based visibility, ownership of publish/archive/update/delete, and
 * pagination.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssignmentApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private record Auth(String token, String email) {
    }

    private Auth teacher;
    private Auth otherTeacher;
    private Auth student;
    private Auth outsider;
    private UUID classroomId;
    private String joinCode;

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

    /** Creates a classroom for the given teacher and returns its id. */
    private UUID createClassroom(Auth owner, String name) throws Exception {
        String response = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.parse(response).read("$.data.joinCode", String.class);
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // match by class name (owner sees only their own)
        com.jayway.jsonpath.DocumentContext ctx = JsonPath.parse(list);
        java.util.List<Object> ids = ctx.read("$.data[?(@.className == '" + name + "')].id");
        return UUID.fromString((String) ids.get(0));
    }

    private String createAssignment(Auth owner, UUID room, String title,
                                    String dueDate, String marks) throws Exception {
        String response = mockMvc.perform(post(
                        "/api/v1/assignments/classroom/" + room)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":" + marks
                                + ",\"dueDate\":\"" + dueDate + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    @BeforeEach
    void setup() throws Exception {
        teacher = register("TEACHER", "T One");
        otherTeacher = register("TEACHER", "T Two");
        student = register("STUDENT", "S One");
        outsider = register("STUDENT", "S Outsider");
        classroomId = createClassroom(teacher, "Physics 202");
        joinCode = JsonPath.parse(mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString())
                .read("$.data[0].joinCode", String.class);
        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());
    }

    private String futureDue() {
        return LocalDateTime.now().plusDays(3).toString();
    }

    // ---------- creation ----------

    @Test
    void studentCannotCreateAssignment() throws Exception {
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"totalMarks\":10,"
                                + "\"dueDate\":\"" + futureDue() + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void teacherCannotCreateInAnotherTeachersClassroom() throws Exception {
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + otherTeacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"totalMarks\":10,"
                                + "\"dueDate\":\"" + futureDue() + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void createValidatesMarksAndDueDate() throws Exception {
        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"zero\",\"totalMarks\":0,"
                                + "\"dueDate\":\"" + futureDue() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("greater than 0")));

        mockMvc.perform(post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"past\",\"totalMarks\":10,"
                                + "\"dueDate\":\"2020-01-01T10:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("future")));
    }

    @Test
    void createStartsAsDraft() throws Exception {
        String id = createAssignment(teacher, classroomId, "Draft HW", futureDue(), "20");
        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.classroomId").value(classroomId.toString()))
                .andExpect(jsonPath("$.data.teacherName").value("T One"));
    }

    // ---------- draft visibility ----------

    @Test
    void draftsAreInvisibleToStudents() throws Exception {
        String id = createAssignment(teacher, classroomId, "Secret draft", futureDue(), "20");

        // detail → 404 (existence not leaked)
        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isNotFound());

        // global list (student: published of enrolled only) → not present
        String list = mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(list, "$.data.content[*].id"))
                .doesNotContain(id);

        // classroom list → filtered out for students
        String roomList = mockMvc.perform(
                        get("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(roomList, "$.data.content[*].id"))
                .doesNotContain(id);

        // but visible to the owning teacher in all of them
        String teacherList = mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(teacherList, "$.data.content[*].id"))
                .contains(id);
    }

    // ---------- publish / archive ----------

    @Test
    void publishFlowAndOwnership() throws Exception {
        String id = createAssignment(teacher, classroomId, "Pub HW", futureDue(), "20");

        // non-owner teacher cannot publish
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + otherTeacher.token()))
                .andExpect(status().isForbidden());
        // student cannot publish
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isForbidden());

        // owner publishes: DRAFT → PUBLISHED, now visible to the student
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk());

        // publishing again → 422
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void archivedAssignmentVisibleReadOnlyButExcludedFromStudentGlobalList()
            throws Exception {
        String id = createAssignment(teacher, classroomId, "Archivable", futureDue(), "20");
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/assignments/" + id + "/archive")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));

        // other teacher cannot archive someone else's work (covered by update
        // tests) — student: excluded from the global PUBLISHED-only list…
        String list = mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(list, "$.data.content[*].id"))
                .doesNotContain(id);

        // …but still visible (read-only) in the classroom listing and detail
        String roomList = mockMvc.perform(
                        get("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(roomList, "$.data.content[*].id"))
                .contains(id);
        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));
    }

    // ---------- update ----------

    @Test
    void updateRestrictedToOwningTeacher() throws Exception {
        String id = createAssignment(teacher, classroomId, "Upd HW", futureDue(), "20");

        mockMvc.perform(put("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + otherTeacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hijacked\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Renamed\",\"totalMarks\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Renamed"));
    }

    // ---------- pagination ----------

    @Test
    void paginationWorks() throws Exception {
        String due = futureDue();
        for (int i = 1; i <= 6; i++) {
            createAssignment(teacher, classroomId, "Page HW " + i, due, "10");
        }

        String page0 = mockMvc.perform(get("/api/v1/assignments?page=0&size=2")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(6))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(page0, "$.data.content[*].title"))
                .containsExactly("Page HW 6", "Page HW 5"); // sorted by createdAt desc

        mockMvc.perform(get("/api/v1/assignments?page=2&size=2")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(2));

        // size is capped at 100 (defensive), invalid page clamps to 0
        mockMvc.perform(get("/api/v1/assignments?page=-5&size=1000")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(100));
    }

    // ---------- delete ----------

    @Test
    void deleteWithoutSubmissionsRemovesAssignment() throws Exception {
        String id = createAssignment(teacher, classroomId, "Gone soon", futureDue(), "5");
        mockMvc.perform(delete("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));
        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteWithSubmissionsArchivesInstead() throws Exception {
        String id = createAssignment(teacher, classroomId, "Has subs", futureDue(), "5");
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/submissions/assignment/" + id)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"my answer\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("archived instead")));

        // still there (history preserved)
        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
    }

    @Test
    void nonEnrolledStudentCannotSeeAssignments() throws Exception {
        String id = createAssignment(teacher, classroomId, "Private", futureDue(), "5");
        mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/assignments/" + id)
                        .header("Authorization", "Bearer " + outsider.token()))
                .andExpect(status().isForbidden());
        String list = mockMvc.perform(get("/api/v1/assignments")
                        .header("Authorization", "Bearer " + outsider.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(list, "$.data.content[*].id"))
                .doesNotContain(id);
    }
}
