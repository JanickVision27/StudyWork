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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * STEPs 17–19 — AI feature gates: authentication/enrollment enforcement,
 * structured responses, no auto-save, plan validation (ids/dates/hours),
 * DRAFT → APPROVED workflow, revision history and cross-student privacy.
 *
 * <p>{@link com.studywork.ai.GeminiClient} is mocked so no network is
 * involved; canned completions exercise the real parser/validator path.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiFeatureApiTest {

    private static final String TEACHER_CODE = "TEST-TEACHER-CODE";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private com.studywork.ai.GeminiClient geminiClient;

    private record Auth(String token, String email) {
    }

    private Auth student;
    private Auth otherStudent;
    private Auth outsider;
    private Auth teacher;
    private UUID classroomId;
    private String assignmentId;
    private String draftAssignmentId;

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

    private String createAssignment(String title, boolean publish) throws Exception {
        String response = mockMvc.perform(
                        post("/api/v1/assignments/classroom/" + classroomId)
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"totalMarks\":50,"
                                + "\"dueDate\":\""
                                + LocalDate.now().plusDays(5) + "T23:59:00\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.parse(response).read("$.data.id", String.class);
        if (publish) {
            mockMvc.perform(post("/api/v1/assignments/" + id + "/publish")
                            .header("Authorization", "Bearer " + teacher.token()))
                    .andExpect(status().isOk());
        }
        return id;
    }

    private String createTask(String title) throws Exception {
        String response = mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"estimatedHours\":2,"
                                + "\"priority\":\"HIGH\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }

    private void stubAi(String json) {
        when(geminiClient.generateContent(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyString(),
                ArgumentMatchers.anyBoolean())).thenReturn(json);
    }

    @BeforeEach
    void setup() throws Exception {
        student = register("STUDENT", "S One");
        otherStudent = register("STUDENT", "S Two");
        outsider = register("STUDENT", "S Outsider");
        teacher = register("TEACHER", "T One");

        String created = mockMvc.perform(post("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"AI Lab\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String joinCode = JsonPath.parse(created).read("$.data.joinCode", String.class);
        String list = mockMvc.perform(get("/api/v1/classrooms")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andReturn().getResponse().getContentAsString();
        java.util.List<Object> ids = JsonPath.parse(list)
                .read("$.data[?(@.className == 'AI Lab')].id");
        classroomId = UUID.fromString((String) ids.get(0));

        for (Auth s : new Auth[]{student, otherStudent}) {
            mockMvc.perform(post("/api/v1/classrooms/join")
                            .header("Authorization", "Bearer " + s.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"joinCode\":\"" + joinCode + "\"}"))
                    .andExpect(status().isOk());
        }

        assignmentId = createAssignment("Essay", true);
        draftAssignmentId = createAssignment("Hidden", false);
    }

    private String explainJson() {
        return """
                {"simpleExplanation":"Write a short essay.",
                 "mainObjective":"Practice argumentation.",
                 "importantRequirements":["Use at least 3 sources"],
                 "expectedDeliverables":["A 1000-word essay"],
                 "importantConstraints":["Chicago style"],
                 "suggestedApproach":"Outline first (general suggestion).",
                 "potentiallyConfusingParts":["What counts as a source?"]}
                """;
    }

    private String breakdownJson() {
        return """
                {"suggestions":[
                  {"title":"Read chapter 3","description":"skim key ideas",
                   "suggestedPriority":"HIGH","estimatedHours":1.5,"suggestedOrder":1},
                  {"title":"Draft outline","description":"list arguments",
                   "suggestedPriority":"MEDIUM","estimatedHours":2,"suggestedOrder":2}]}
                """;
    }

    // ==================================================================
    // STEP 17 — explain
    // ==================================================================

    @Test
    void explainReturnsAllStructuredFields() throws Exception {
        stubAi(explainJson());

        String body = mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.simpleExplanation")
                        .value("Write a short essay."))
                .andExpect(jsonPath("$.data.mainObjective")
                        .value("Practice argumentation."))
                .andExpect(jsonPath("$.data.importantRequirements[0]")
                        .value("Use at least 3 sources"))
                .andExpect(jsonPath("$.data.expectedDeliverables[0]")
                        .value("A 1000-word essay"))
                .andExpect(jsonPath("$.data.importantConstraints[0]")
                        .value("Chicago style"))
                .andExpect(jsonPath("$.data.suggestedApproach").isNotEmpty())
                .andExpect(jsonPath("$.data.potentiallyConfusingParts[0]")
                        .value("What counts as a source?"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("password");
    }

    @Test
    void explainRequiresEnrollmentAndAuthentication() throws Exception {
        stubAi(explainJson());

        // non-enrolled student → 403, AI never called for them
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + outsider.token()))
                .andExpect(status().isForbidden());

        // teacher → 403 (student-only feature)
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isForbidden());

        // anonymous → 401
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain"))
                .andExpect(status().isUnauthorized());

        // draft assignment → 404 (hidden from students)
        mockMvc.perform(post("/api/v1/ai/assignments/" + draftAssignmentId + "/explain")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void explainWithUnparseableAiResponseReturns422() throws Exception {
        stubAi("this is not json at all");
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/explain")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ==================================================================
    // STEP 18 — breakdown + selective save
    // ==================================================================

    @Test
    void breakdownReturnsStructuredSuggestionsWithoutSavingAnything() throws Exception {
        stubAi(breakdownJson());

        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.suggestions.length()").value(2))
                .andExpect(jsonPath("$.data.suggestions[0].title")
                        .value("Read chapter 3"))
                .andExpect(jsonPath("$.data.suggestions[0].suggestedPriority")
                        .value("HIGH"))
                .andExpect(jsonPath("$.data.suggestions[0].estimatedHours").value(1.5))
                .andExpect(jsonPath("$.data.suggestions[0].suggestedOrder").value(1));

        // NO auto-save: the student has zero study tasks
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void breakdownRejectsEmptySuggestions() throws Exception {
        stubAi("{\"suggestions\":[]}");
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void selectedSuggestionsAreSavedAsLinkedTasks() throws Exception {
        String request = """
                {"suggestions":[
                  {"title":"Read chapter 3","description":"skim",
                   "suggestedPriority":"HIGH","estimatedHours":1.5,"suggestedOrder":1},
                  {"title":"Draft outline","description":"list",
                   "suggestedPriority":"MEDIUM","estimatedHours":2,"suggestedOrder":2}]}
                """;
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown/tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].assignmentTitle").value("Essay"))
                .andExpect(jsonPath("$.data[0].status").value("TODO"))
                .andExpect(jsonPath("$.data[0].priority").value("HIGH"));

        // now visible as real tasks
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void savingSkipsDuplicateTaskTitles() throws Exception {
        // pre-existing linked task with the same title
        String existing = """
                {"title":"Read chapter 3","estimatedHours":1,
                 "assignmentId":"%s"}
                """.formatted(assignmentId);
        mockMvc.perform(post("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(existing))
                .andExpect(status().isCreated());

        String request = """
                {"suggestions":[
                  {"title":"Read chapter 3","description":"dup",
                   "suggestedPriority":"HIGH","estimatedHours":1.5,"suggestedOrder":1},
                  {"title":"New unique task","description":"fresh",
                   "suggestedPriority":"LOW","estimatedHours":1,"suggestedOrder":2}]}
                """;
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown/tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("New unique task"));

        // total: existing + new = 2 (duplicate skipped, nothing overwritten)
        mockMvc.perform(get("/api/v1/study-tasks")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void savingBreakdownTasksRequiresEnrollmentAndSelection() throws Exception {
        String one = """
                {"suggestions":[{"title":"t","estimatedHours":1,
                 "suggestedPriority":"LOW","suggestedOrder":1}]}
                """;
        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown/tasks")
                        .header("Authorization", "Bearer " + outsider.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(one))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/ai/assignments/" + assignmentId + "/breakdown/tasks")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suggestions\":[]}"))
                .andExpect(status().isBadRequest());
    }

    // ==================================================================
    // STEP 19 — study plans
    // ==================================================================

    @Test
    void generateValidatesWindowAndHoursBeforeCallingAi() throws Exception {
        createTask("plan me");

        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + LocalDate.now().plusDays(5)
                                + "\",\"endDate\":\"" + LocalDate.now().plusDays(2)
                                + "\",\"availableHoursPerDay\":2}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + LocalDate.now().plusDays(1)
                                + "\",\"endDate\":\"" + LocalDate.now().plusDays(3)
                                + "\",\"availableHoursPerDay\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void generateSavesDraftPlanWithResolvedTaskTitles() throws Exception {
        String taskId = createTask("Master calculus");
        String start = LocalDate.now().plusDays(1).toString();
        String end = LocalDate.now().plusDays(3).toString();
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1.5,"aiReason":"morning focus block"}]}
                """.formatted(taskId, start));

        String body = mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + end + "\",\"availableHoursPerDay\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].taskId").value(taskId))
                .andExpect(jsonPath("$.data.items[0].taskTitle")
                        .value("Master calculus"))
                .andExpect(jsonPath("$.data.items[0].scheduledDate").value(start))
                .andExpect(jsonPath("$.data.items[0].allocatedHours").value(1.5))
                .andExpect(jsonPath("$.data.items[0].aiReason")
                        .value("morning focus block"))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(body, "$.data.id")).isNotBlank();
    }

    @Test
    void generateRejectsForeignOrUnknownTaskIds() throws Exception {
        createTask("real task");
        String start = LocalDate.now().plusDays(1).toString();
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"fabricated"}]}
                """.formatted(UUID.randomUUID(), start));

        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + LocalDate.now().plusDays(3)
                                + "\",\"availableHoursPerDay\":3}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("unknown or not-eligible")));

        // nothing was persisted
        mockMvc.perform(get("/api/v1/ai/study-plans")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void generateRejectsDatesOutsideWindowAndDailyOverload() throws Exception {
        String taskId = createTask("bounded");
        String start = LocalDate.now().plusDays(1).toString();
        String end = LocalDate.now().plusDays(3).toString();

        // date outside the window
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"x"}]}
                """.formatted(taskId, LocalDate.now().plusDays(10)));
        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + end + "\",\"availableHoursPerDay\":2}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("outside the plan window")));

        // Daily overload: two DIFFERENT tasks, 1.5 + 0.7 = 2.2 > 2.0 limit.
        String taskId2 = createTask("second task");
        stubAi("""
                {"items":[
                  {"taskId":"%s","scheduledDate":"%s","allocatedHours":1.5,"aiReason":"a"},
                  {"taskId":"%s","scheduledDate":"%s","allocatedHours":0.7,"aiReason":"b"}]}
                """.formatted(taskId, start, taskId2, start));
        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + end + "\",\"availableHoursPerDay\":2}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("daily limit")));
    }

    @Test
    void generateWithoutPendingTasksFailsFastWithoutCallingAi() throws Exception {
        mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + LocalDate.now().plusDays(1)
                                + "\",\"endDate\":\"" + LocalDate.now().plusDays(3)
                                + "\",\"availableHoursPerDay\":2}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("No pending study tasks")));
    }

    @Test
    void approveChangesDraftToApprovedAndRejectsSecondApproval() throws Exception {
        String planId = generateSimplePlan();

        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void planAccessIsOwnerOnly() throws Exception {
        String planId = generateSimplePlan();

        // another enrolled student cannot see it
        mockMvc.perform(get("/api/v1/ai/study-plans/" + planId)
                        .header("Authorization", "Bearer " + otherStudent.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + otherStudent.token()))
                .andExpect(status().isNotFound());
        // teacher → 403 (student feature)
        mockMvc.perform(get("/api/v1/ai/study-plans/" + planId)
                        .header("Authorization", "Bearer " + teacher.token()))
                .andExpect(status().isForbidden());
        // anonymous → 401
        mockMvc.perform(get("/api/v1/ai/study-plans/" + planId))
                .andExpect(status().isUnauthorized());

        // owner sees exactly their own plans
        String list = mockMvc.perform(get("/api/v1/ai/study-plans")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(list, "$.data[*].id"))
                .containsExactly(planId);
    }

    @Test
    void reviseKeepsHistoryAndReturnsNewDraft() throws Exception {
        String originalPlanId = generateSimplePlan();
        String taskId = createTask("revise target");
        String start = LocalDate.now().plusDays(1).toString();
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":2,"aiReason":"revised slot"}]}
                """.formatted(taskId, LocalDate.now().plusDays(2)));

        String body = mockMvc.perform(post(
                        "/api/v1/ai/study-plans/" + originalPlanId + "/revise")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"more time on weekends\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.items[0].aiReason").value("revised slot"))
                .andReturn().getResponse().getContentAsString();
        String revisedId = JsonPath.parse(body).read("$.data.id", String.class);
        assertThat(revisedId).isNotEqualTo(originalPlanId);

        // history kept: old plan still exists, archived, with its items
        mockMvc.perform(get("/api/v1/ai/study-plans/" + originalPlanId)
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.data.items.length()").value(1));

        // both versions listed for the owner
        String list = mockMvc.perform(get("/api/v1/ai/study-plans")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(
                JsonPath.<java.util.List<String>>read(list, "$.data[*].id"))
                .containsExactlyInAnyOrder(originalPlanId, revisedId);
    }

    @Test
    void reviseRequiresDraftStatusAndOwner() throws Exception {
        String planId = generateSimplePlan();
        stubAi("{\"items\":[]}");

        // approved → cannot revise
        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/approve")
                        .header("Authorization", "Bearer " + student.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/revise")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"tweak\"}"))
                .andExpect(status().isUnprocessableEntity());

        // other student → 404
        mockMvc.perform(post("/api/v1/ai/study-plans/" + planId + "/revise")
                        .header("Authorization", "Bearer " + otherStudent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"tweak\"}"))
                .andExpect(status().isNotFound());
    }

    // ---------- helpers ----------

    private String generateSimplePlan() throws Exception {
        String taskId = createTask("simple plan task");
        String start = LocalDate.now().plusDays(1).toString();
        stubAi("""
                {"items":[{"taskId":"%s","scheduledDate":"%s",
                  "allocatedHours":1,"aiReason":"slot"}]}
                """.formatted(taskId, start));
        String response = mockMvc.perform(post("/api/v1/ai/study-plans/generate")
                        .header("Authorization", "Bearer " + student.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"" + start + "\",\"endDate\":\""
                                + LocalDate.now().plusDays(3)
                                + "\",\"availableHoursPerDay\":3}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.parse(response).read("$.data.id", String.class);
    }
}
