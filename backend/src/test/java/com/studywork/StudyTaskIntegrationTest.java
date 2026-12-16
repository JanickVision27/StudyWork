package com.studywork;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * STEP 22 — study task integration: full CRUD + ownership isolation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudyTaskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String studentAToken;
    private String studentBToken;

    private String register(String name) throws Exception {
        String email = "user-" + UUID.randomUUID() + "@studywork.test";
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"email\":\"" + email
                                + "\",\"password\":\"password123\","
                                + "\"role\":\"STUDENT\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.token", String.class);
    }

    @BeforeEach
    void setUp() throws Exception {
        studentAToken = register("Task Owner A");
        studentBToken = register("Task Owner B");
    }

    @Test
    void fullCrudLifecycleForOwnTask() throws Exception {
        // create
        String created = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Read chapter 5\",\"description\":\"skim\","
                                + "\"priority\":\"HIGH\",\"estimatedHours\":1.5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("TODO"))
                .andExpect(jsonPath("$.data.priority").value("HIGH"))
                .andExpect(jsonPath("$.data.estimatedHours").value(1.5))
                .andReturn().getResponse().getContentAsString();
        String taskId = JsonPath.parse(created).read("$.data.id", String.class);

        // read (single + list)
        mockMvc.perform(get("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Read chapter 5"));
        String list = mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(list, "$.data.content[*].id"))
                .containsExactly(taskId);

        // update
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Read chapter 5 (revised)\","
                                + "\"priority\":\"LOW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title")
                        .value("Read chapter 5 (revised)"))
                .andExpect(jsonPath("$.data.priority").value("LOW"));

        // status: TODO → IN_PROGRESS → COMPLETED
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        // invalid transition → 422
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"TODO\"}"))
                .andExpect(status().isUnprocessableEntity());

        // upcoming list includes nothing (no dueDate) — endpoint still works
        mockMvc.perform(get("/api/v1/study-tasks/upcoming")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk());

        // delete
        mockMvc.perform(delete("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void ownershipIsolationAcrossStudents() throws Exception {
        String created = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"private\",\"estimatedHours\":1}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String taskId = JsonPath.parse(created).read("$.data.id", String.class);

        // student B can neither read nor mutate student A's task (404)
        mockMvc.perform(get("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/study-tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + studentBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/study-tasks/" + taskId)
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isNotFound());

        // student B's own list never contains A's task
        String listB = mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(listB, "$.data.content[*].id"))
                .doesNotContain(taskId);
    }

    @Test
    void perTaskRemindersSurviveApprovalAndRespectOwnership() throws Exception {
        String approved = mockMvc.perform(post("/api/v1/study-plans/approve")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"startDate":"2030-05-01","endDate":"2030-05-02","availableHoursPerDay":3,
                             "reminderType":"DAY_BEFORE","days":[{"date":"2030-05-01","tasks":[
                               {"title":"Read","guideSteps":["Review"],"reminderType":"SAME_DAY"},
                               {"title":"Write","guideSteps":["Outline"],"reminderType":"NONE"},
                               {"title":"Practice","guideSteps":["Solve"]}
                             ]}]}
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].reminderType").value("SAME_DAY"))
                .andExpect(jsonPath("$.data.items[1].reminderType").value("NONE"))
                .andExpect(jsonPath("$.data.items[2].reminderType").value("DAY_BEFORE"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.parse(approved).read("$.data.items[0].taskId", String.class));
        String path = "/api/v1/study-tasks/" + id;
        mockMvc.perform(put(path).header("Authorization", "Bearer " + studentBToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reminderType\":\"NONE\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(path).header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reminderType\":\"ON_DAY\"}"))
                .andExpect(status().isBadRequest());

        markDelivered(id);
        updateReminder(path, "SAME_DAY", "2030-05-01T12:00:00");
        assertDeliveryState(id, true);
        updateReminder(path, "DAY_BEFORE", "2030-05-01T12:00:00");
        assertDeliveryState(id, false);
        markDelivered(id);
        updateReminder(path, "DAY_BEFORE", "2030-05-02T12:00:00");
        assertDeliveryState(id, false);
        mockMvc.perform(get(path).header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reminderType").value("DAY_BEFORE"));
    }

    private void markDelivered(UUID id) {
        jdbc.update("""
                UPDATE study_tasks SET reminder_sent = true, reminder_email_sent = true,
                    reminder_email_attempts = 2, reminder_email_key = ? WHERE id = ?
                """, UUID.randomUUID(), id);
    }

    private void assertDeliveryState(UUID id, boolean sent) {
        var state = jdbc.queryForMap("""
                SELECT reminder_sent, reminder_email_sent, reminder_email_attempts, reminder_email_key
                FROM study_tasks WHERE id = ?
                """, id);
        assertThat(state.get("reminder_sent")).isEqualTo(sent);
        assertThat(state.get("reminder_email_sent")).isEqualTo(sent);
        assertThat(state.get("reminder_email_attempts")).isEqualTo(sent ? 2 : 0);
        assertThat(state.get("reminder_email_key") != null).isEqualTo(sent);
    }

    private void updateReminder(String path, String type, String date) throws Exception {
        mockMvc.perform(put(path).header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"reminderType":"%s","dueDate":"%s"}
                            """.formatted(type, date)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reminderType").value(type));
    }
}
