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
 * STEP 22 — study task integration: full CRUD + ownership isolation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudyTaskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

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
}
