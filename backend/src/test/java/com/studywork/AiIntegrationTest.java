package com.studywork;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEP 22 — AI integration with a mocked Gemini client: every AI endpoint
 * (explain, breakdown, selective save, plan generate/approve/revise/list)
 * works end-to-end without any external service or API key.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiIntegrationTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private com.studywork.ai.GeminiClient geminiClient;

    private String studentToken;
    private String assignmentId;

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

    private void stubAi(String json) {
        when(geminiClient.generateContent(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
                ArgumentMatchers.anyBoolean())).thenReturn(json);
    }

    @BeforeEach
    void setUp() throws Exception {
        String teacherToken = register("TEACHER", "AI Teacher");
        studentToken = register("STUDENT", "AI Student");

        String room = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"AI Room\"}"))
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
                        .content("{\"title\":\"AI Essay\",\"totalMarks\":50,"
                                + "\"dueDate\":\""
                                + LocalDate.now().plusDays(5) + "T23:59:00\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assignmentId = JsonPath.parse(assignment).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/assignments/" + assignmentId + "/publish")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());
    }

    @Test
    void explainEndpointReturnsStructuredAiResponse() throws Exception {
        stubAi("""
                {"simpleExplanation":"Write a 1000-word essay.",
                 "mainObjective":"Practice argumentation.",
                 "importantRequirements":["Use 3 sources"],
                 "expectedDeliverables":["Essay document"],
                 "importantConstraints":["Chicago citation"],
                 "suggestedApproach":"Outline first (suggestion)",
                 "potentiallyConfusingParts":["Citation rules"]}
                """);

        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.simpleExplanation")
                        .value("Write a 1000-word essay."))
                .andExpect(jsonPath("$.data.mainObjective")
                        .value("Practice argumentation."))
                .andExpect(jsonPath("$.data.importantRequirements[0]")
                        .value("Use 3 sources"))
                .andExpect(jsonPath("$.data.expectedDeliverables[0]")
                        .value("Essay document"))
                .andExpect(jsonPath("$.data.importantConstraints[0]")
                        .value("Chicago citation"))
                .andExpect(jsonPath("$.data.suggestedApproach").isNotEmpty())
                .andExpect(jsonPath("$.data.potentiallyConfusingParts[0]")
                        .value("Citation rules"));
    }

    @Test
    void breakdownThenSelectiveSaveWorkflow() throws Exception {
        stubAi("""
                {"suggestions":[
                  {"title":"Read sources","description":"skim",
                   "suggestedPriority":"HIGH","estimatedHours":2,"suggestedOrder":1},
                  {"title":"Draft outline","description":"plan",
                   "suggestedPriority":"MEDIUM","estimatedHours":1,"suggestedOrder":2}]}
                """);

        // 1. breakdown returns suggestions and saves NOTHING
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.suggestions.length()").value(2))
                .andExpect(jsonPath("$.data.suggestions[0].title")
                        .value("Read sources"));
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // 2. save ONLY the first selected suggestion
        mockMvc.perform(post(
                        "/api/v1/ai/assignments/" + assignmentId + "/breakdown/tasks")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suggestions\":["
                                + "{\"title\":\"Read sources\",\"description\":\"skim\","
                                + "\"suggestedPriority\":\"HIGH\","
                                + "\"estimatedHours\":2,\"suggestedOrder\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Read sources"))
                .andExpect(jsonPath("$.data[0].assignmentTitle").value("AI Essay"))
                .andExpect(jsonPath("$.data[0].status").value("TODO"));

        // exactly one task exists — the unselected suggestion was not saved
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void studyPlanGenerateApproveReviseWorkflow() throws Exception {
        // two pending tasks to schedule
        String t1 = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Plan task one\",\"estimatedHours\":2}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String taskOneId = JsonPath.parse(t1).read("$.data.id", String.class);
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Plan task two\",\"estimatedHours\":1}"))
                .andExpect(status().isCreated());

        String start = LocalDate.now().plusDays(1).toString();
        String end = LocalDate.now().plusDays(3).toString();

        // 1. generate (mocked Gemini returns a valid plan for task one)
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":2,"aiReason":"deep work block"}]}
                """.formatted(taskOneId, start));
        String generated = mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + end + "\",\"availableHoursPerDay\":4}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].taskTitle")
                        .value("Plan task one"))
                .andExpect(jsonPath("$.data.items[0].aiReason")
                        .value("deep work block"))
                .andReturn().getResponse().getContentAsString();
        String planId = JsonPath.parse(generated).read("$.data.id", String.class);

        // 2. invalid AI output → 422 and nothing saved
        stubAi("{\"items\":[{\"taskId\":\"" + UUID.randomUUID()
                + "\",\"scheduledDate\":\"" + start
                + "\",\"allocatedHours\":1,\"aiReason\":\"x\"}]}");
        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + end + "\",\"availableHoursPerDay\":4}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false));

        // 3. approve DRAFT → APPROVED
        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 4. approved plans cannot be revised anymore
        stubAi("{\"items\":[]}");
        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/revise")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"more weekend time\"}"))
                .andExpect(status().isUnprocessableEntity());

        // 5. revision works on a fresh DRAFT and keeps history
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"revised block"}]}
                """.formatted(taskOneId, start));
        String second = mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + end + "\",\"availableHoursPerDay\":4}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String secondPlanId = JsonPath.parse(second).read("$.data.id", String.class);

        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"after feedback"}]}
                """.formatted(taskOneId, start));
        String revised = mockMvc.perform(post(
                        "/api/v1/ai/study-plans/" + secondPlanId + "/revise")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"shorter sessions\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        String revisedId = JsonPath.parse(revised).read("$.data.id", String.class);
        assertThat(revisedId).isNotEqualTo(secondPlanId);

        // old plan archived (history kept), both listed for the owner
        mockMvc.perform(get("/api/v1/ai/study-plans/" + secondPlanId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.data.items.length()").value(1));
        String list = mockMvc.perform(get("/api/v1/ai/study-plans")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(list, "$.data[*].id");
        assertThat(ids).contains(planId, secondPlanId, revisedId);
    }

    @Test
    void aiErrorsAndAccessRulesSurfaceCorrectly() throws Exception {
        // Gemini failure → mapped status, safe message
        when(geminiClient.generateContent(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
                ArgumentMatchers.anyBoolean()))
                .thenThrow(new com.studywork.exception.AiServiceException(
                        "Gemini rate limited",
                        org.springframework.http.HttpStatus.TOO_MANY_REQUESTS));
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false));

        // unenrolled student → 403
        String outsider = register("STUDENT", "AI Outsider");
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + outsider))
                .andExpect(status().isForbidden());

        // anonymous → 401
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain"))
                .andExpect(status().isUnauthorized());
    }
}
