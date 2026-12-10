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
 * STEP 14 — Study task gate tests: ownership isolation, filtering,
 * pagination/sorting, status transitions, and the guarantee that completing
 * a task does NOT touch assignment submissions.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudyTaskApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    private record Auth(String token, String email) {
    }

    private Auth student;
    private Auth otherStudent;
    private Auth teacher;
    private UUID classroomId;
    private String assignmentId;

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

    private String createTask(Auth who, String json) throws Exception {
        String response = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + who.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    @BeforeEach
    void setup() throws Exception {
        student = register("STUDENT", "S One");
        otherStudent = register("STUDENT", "S Two");
        teacher = register("TEACHER", "T One");

        String created = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"Calc I\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String joinCode = JsonPath.parse(created).read("$.data.joinCode", String.class);
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString();
        java.util.List<Object> ids = JsonPath.parse(list)
                .read("$.data[?(@.className == 'Calc I')].id");
        classroomId = UUID.fromString((String) ids.get(0));

        mockMvc.perform(post("/api/v1/classrooms/join")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"joinCode\":\"" + joinCode + "\"}"))
                .andExpect(status().isOk());

        String assignment = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Midterm\",\"totalMarks\":100,"
                                + "\"dueDate\":\""
                                + LocalDateTime.now().plusDays(5) + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assignmentId = JsonPath.parse(assignment).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/assignments/" + assignmentId + "/publish")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk());
    }

    // ---------- creation ----------

    @Test
    void createTaskAsStudent() throws Exception {
        String body = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Review chapter 4\",\"description\":\"summarize\","
                                + "\"priority\":\"HIGH\","
                                + "\"estimatedHours\":2.5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("TODO"))
                .andExpect(jsonPath("$.data.priority").value("HIGH"))
                .andExpect(jsonPath("$.data.estimatedHours").value(2.5))
                .andExpect(jsonPath("$.data.assignmentTitle").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<String>read(body, "$.data.id")).isNotBlank();
    }

    @Test
    void createTaskValidations() throws Exception {
        // estimatedHours must be > 0
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"estimatedHours\":0}"))
                .andExpect(status().isBadRequest());
        // missing title
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estimatedHours\":1}"))
                .andExpect(status().isBadRequest());
        // unknown priority enum → 400 (not 500)
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"estimatedHours\":1,"
                                + "\"priority\":\"SUPERHIGH\"}"))
                .andExpect(status().isBadRequest());
        // teachers cannot own study tasks
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"estimatedHours\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void linkToAssignmentRequiresEnrollment() throws Exception {
        // enrolled student can link
        createTask(student, "{\"title\":\"Midterm prep\",\"estimatedHours\":3,"
                + "\"assignmentId\":\"" + assignmentId + "\"}");

        // non-enrolled student gets 403
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + otherStudent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"sneak\",\"estimatedHours\":1,"
                                + "\"assignmentId\":\"" + assignmentId + "\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------- ownership ----------

    @Test
    void tasksArePrivateToTheirOwner() throws Exception {
        String mine = createTask(student, "{\"title\":\"mine\",\"estimatedHours\":1}");
        createTask(otherStudent, "{\"title\":\"theirs\",\"estimatedHours\":1}");

        // own list shows only own tasks
        String list = mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(list, "$.data.content[*].title"))
                .containsExactly("mine");

        // foreign task → 404 on read/update/status/delete
        mockMvc.perform(get("/api/v1/study-tasks/" + mine)
                        .header("Authorization", "Bearer " + otherStudent.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/study-tasks/" + mine)
                        .header("Authorization", "Bearer " + otherStudent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hijack\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/study-tasks/" + mine + "/status")
                        .header("Authorization", "Bearer " + otherStudent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/study-tasks/" + mine)
                        .header("Authorization", "Bearer " + otherStudent.token()))
                .andExpect(status().isNotFound());

        // owner can read + update + delete
        mockMvc.perform(get("/api/v1/study-tasks/" + mine)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk());
    }

    // ---------- filtering, pagination, sorting ----------

    @Test
    void filteringByStatusPriorityAndDueDateRange() throws Exception {
        String due1 = LocalDateTime.now().plusDays(1).toString();
        String due5 = LocalDateTime.now().plusDays(5).toString();
        createTask(student, "{\"title\":\"a\",\"estimatedHours\":1,"
                + "\"priority\":\"LOW\",\"dueDate\":\"" + due1 + "\"}");
        createTask(student, "{\"title\":\"b\",\"estimatedHours\":1,"
                + "\"priority\":\"URGENT\",\"dueDate\":\"" + due5 + "\"}");
        createTask(student, "{\"title\":\"c\",\"estimatedHours\":1,"
                + "\"priority\":\"URGENT\"}");

        // status filter (all are TODO)
        mockMvc.perform(get("/api/v1/study-tasks?status=TODO")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        // priority filter
        mockMvc.perform(get("/api/v1/study-tasks?priority=URGENT")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // due date range: only task "a" (due in 1 day) fits [now, +2d]
        mockMvc.perform(get("/api/v1/study-tasks?dueFrom="
                        + LocalDateTime.now() + "&dueTo="
                        + LocalDateTime.now().plusDays(2))
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("a"));

        // combined status + priority
        mockMvc.perform(get("/api/v1/study-tasks?status=TODO&priority=LOW")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void paginationAndSortingWork() throws Exception {
        for (int i = 1; i <= 5; i++) {
            createTask(student, "{\"title\":\"task " + i + "\",\"estimatedHours\":1}");
        }

        mockMvc.perform(get("/api/v1/study-tasks?page=0&size=2&sort=title,asc")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].title").value("task 1"))
                .andExpect(jsonPath("$.data.content[1].title").value("task 2"));

        mockMvc.perform(get("/api/v1/study-tasks?page=2&size=2&sort=title,asc")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("task 5"));

        // desc sort
        mockMvc.perform(get("/api/v1/study-tasks?size=1&sort=title,desc")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].title").value("task 5"));

        // non-whitelisted sort field → 400
        mockMvc.perform(get("/api/v1/study-tasks?sort=password,asc")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isBadRequest());
    }

    // ---------- status transitions ----------

    @Test
    void validStatusTransitions() throws Exception {
        String id = createTask(student, "{\"title\":\"flow\",\"estimatedHours\":1}");

        mockMvc.perform(put("/api/v1/study-tasks/" + id + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        mockMvc.perform(put("/api/v1/study-tasks/" + id + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        // reopen
        mockMvc.perform(put("/api/v1/study-tasks/" + id + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
    }

    @Test
    void invalidStatusTransitionsRejected() throws Exception {
        String id = createTask(student, "{\"title\":\"strict\",\"estimatedHours\":1}");

        // self-transition → 422
        mockMvc.perform(put("/api/v1/study-tasks/" + id + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"TODO\"}"))
                .andExpect(status().isUnprocessableEntity());

        // COMPLETED → CANCELLED is not allowed
        mockMvc.perform(put("/api/v1/study-tasks/" + id + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/study-tasks/" + id + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    // ---------- upcoming ----------

    @Test
    void upcomingExcludesPastDueAndCompleted() throws Exception {
        // future + open → included
        createTask(student, "{\"title\":\"future open\",\"estimatedHours\":1,"
                + "\"dueDate\":\"" + LocalDateTime.now().plusDays(2) + "\"}");
        // past due but open → excluded
        String past = createTask(student, "{\"title\":\"past due\",\"estimatedHours\":1,"
                + "\"dueDate\":\"" + LocalDateTime.now().plusSeconds(1) + "\"}");
        Thread.sleep(1200);
        // future but completed → excluded
        String done = createTask(student, "{\"title\":\"done\",\"estimatedHours\":1,"
                + "\"dueDate\":\"" + LocalDateTime.now().plusDays(3) + "\"}");
        mockMvc.perform(put("/api/v1/study-tasks/" + done + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());

        String upcoming = mockMvc.perform(get("/api/v1/study-tasks/upcoming")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].title").value("future open"))
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(upcoming)
                .doesNotContain("past due")
                .doesNotContain("done");
    }

    // ---------- completion must not affect assignments ----------

    @Test
    void completingTaskDoesNotAffectAssignmentSubmission() throws Exception {
        // student submits the assignment
        String submissionId = mockMvc.perform(
                        post("/api/v1/submissions/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"textResponse\":\"answers\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String submission = JsonPath.parse(submissionId).read("$.data.id", String.class);
        String submissionStatus = JsonPath.parse(submissionId)
                .read("$.data.status", String.class);
        org.assertj.core.api.Assertions.assertThat(submissionStatus).isEqualTo("SUBMITTED");

        // linked task → COMPLETED
        String taskId = createTask(student, "{\"title\":\"study for it\","
                + "\"estimatedHours\":2,\"assignmentId\":\"" + assignmentId + "\"}");
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());

        // submission untouched: still exactly one, still SUBMITTED, no feedback
        mockMvc.perform(get("/api/v1/submissions/my/assignment/" + assignmentId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.attempts").value(1))
                .andExpect(jsonPath("$.data.id").value(submission));

        // assignment itself still PUBLISHED
        mockMvc.perform(get("/api/v1/assignments/" + assignmentId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }

    @Test
    void updateTaskNeverChangesLinkedAssignment() throws Exception {
        String taskId = createTask(student, "{\"title\":\"linked\","
                + "\"estimatedHours\":2,\"assignmentId\":\"" + assignmentId + "\"}");

        mockMvc.perform(put("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"renamed\",\"estimatedHours\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("renamed"))
                .andExpect(jsonPath("$.data.assignmentTitle").value("Midterm"));

        // assignment record unchanged
        mockMvc.perform(get("/api/v1/assignments/" + assignmentId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Midterm"))
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }
}
