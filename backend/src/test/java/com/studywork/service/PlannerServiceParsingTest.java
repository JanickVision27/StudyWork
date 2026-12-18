package com.studywork.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studywork.ai.AiResponseParser;
import com.studywork.dto.response.PlannerChatResponse;
import com.studywork.dto.response.PlannerDraft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.studywork.ai.GeminiClient;
import com.studywork.dto.request.PlannerGenerateRequest;
import com.studywork.dto.request.PlannerChatRequest;
import com.studywork.entity.User;
import com.studywork.enums.Role;
import com.studywork.exception.AiServiceException;
import com.studywork.repository.UserRepository;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.Optional;
import java.time.LocalDate;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.assertj.core.api.Assertions.assertThat;

class PlannerServiceParsingTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private PlannerService service;
    private final LocalDate fallbackDate = LocalDate.of(2026, 12, 14);

    @BeforeEach
    void setUp() {
        service = new PlannerService(null, new AiResponseParser(mapper), mapper,
                null, null, null, null, null, null, null);
    }

    @Test
    void customPlanUsesOnlyRequestedSubjectAndRejectsTruncatedProviderOutput() {
        var users = mock(UserRepository.class);
        var student = new User();
        student.setRole(Role.STUDENT);
        String email = "student@example.test";
        when(users.findByEmail(email)).thenReturn(Optional.of(student));
        var ai = mock(GeminiClient.class);
        var planner = new PlannerService(ai, new AiResponseParser(mapper), mapper,
                users, null, null, null, null, null, null);
        var request = new PlannerGenerateRequest();
        request.setCustomSubject("Java Programming");
        request.setCustomFocus("Collections and JDBC");
        request.setStartDate(fallbackDate);
        request.setEndDate(fallbackDate.plusDays(6));
        request.setAvailableHoursPerDay(BigDecimal.ONE);
        when(ai.generateContent(anyString(), contains("Collections and JDBC"), eq(true)))
                .thenReturn("""
                    {"days":[{"date":"2026-12-14","tasks":[{"title":"Practice lists",
                     "description":"Build a list","priority":"MEDIUM","durationMinutes":45,
                     "guideSteps":["Create an ArrayList", "Add an item"]}]}]}
                    """, "{");
        var draft = planner.generate(email, request);
        assertThat(draft.getAssignmentId()).isNull();
        assertThat(draft.getAssignmentTitle()).isEqualTo("Java Programming");
        assertThatThrownBy(() -> planner.generate(email, request))
                .isInstanceOfSatisfying(AiServiceException.class, ex ->
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void appliesEveryTaskWordingWithoutAiOrRetainingTheStaleDailyLimit() {
        var users = mock(UserRepository.class);
        var student = new User();
        student.setRole(Role.STUDENT);
        String email = "student@example.test";
        when(users.findByEmail(email)).thenReturn(Optional.of(student));
        var ai = mock(GeminiClient.class);
        var planner = new PlannerService(ai, new AiResponseParser(mapper), mapper,
                users, null, null, null, null, null, null);

        var draft = new PlannerDraft();
        draft.setStartDate(LocalDate.of(2026, 12, 18));
        draft.setEndDate(LocalDate.of(2026, 12, 20));
        draft.setAvailableHoursPerDay(BigDecimal.valueOf(2));
        for (int i = 0; i < 3; i++) {
            var day = new PlannerDraft.PlannerDay();
            day.setDate(draft.getStartDate().plusDays(i));
            var task = new PlannerDraft.PlannerTask();
            task.setTitle("Practice session " + i);
            task.setDescription("Complete the practice questions.");
            task.setDurationMinutes(60);
            task.setGuideSteps(java.util.List.of("Review the notes", "Solve the questions"));
            day.getTasks().add(task);
            draft.getDays().add(day);
        }
        var request = new PlannerChatRequest();
        request.setCurrentDraft(mapper.valueToTree(draft));
        request.setUserPrompt("make it every task 3 hrs and remove the task on sunday");

        var result = planner.modify(email, request);

        assertThat(result.draft().getAvailableHoursPerDay()).isEqualByComparingTo("3");
        assertThat(result.draft().getDays()).extracting(PlannerDraft.PlannerDay::getDate)
                .containsExactly(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 19));
        for (var day : result.draft().getDays()) {
            assertThat(day.getTasks()).hasSize(1);
            assertThat(day.getTasks().getFirst().getDurationMinutes()).isEqualTo(180);
        }
        verifyNoInteractions(ai);
    }

    @Test
    void parsesPlanAfterReasoningChatterAndMarkdownFence() {
        String response = """
                <think>Need to organize the work first.</think>
                Sure! Here is the study plan:
                ```json
                {"days":[{"date":"2026-12-14","tasks":[
                  {"title":"Review key concepts","description":"Review and summarize the main concepts.",
                   "priority":"HIGH","durationMinutes":45,"guideSteps":["Read notes","Write summary"]}
                ]}]}
                ```
                """;

        PlannerDraft draft = service.parsePlannerDraft(response, fallbackDate);

        assertThat(draft.getDays()).hasSize(1);
        assertThat(draft.getDays().get(0).getDate()).isEqualTo(fallbackDate);
        assertThat(draft.getDays().get(0).getTasks().get(0).getTitle())
                .isEqualTo("Review key concepts");
    }

    @Test
    void convertsWrappedTaskArraysIntoDatedPlannerDays() {
        String response = """
                <reasoning>Build a concise task list.</reasoning>
                {"subtasks":[
                  {"title":"Practice sample problems","description":"Solve sample problems and check each answer.",
                   "priority":"MEDIUM","durationMinutes":60,"guideSteps":["Choose problems","Check solutions"]}
                ]}
                """;

        PlannerDraft draft = service.parsePlannerDraft(response, fallbackDate);

        assertThat(draft.getDays()).hasSize(1);
        assertThat(draft.getDays().get(0).getDate()).isEqualTo(fallbackDate);
        assertThat(draft.getDays().get(0).getTasks()).hasSize(1);
        assertThat(draft.getDays().get(0).getTasks().get(0).getTitle())
                .isEqualTo("Practice sample problems");
    }

    @Test
    void acceptsRootTaskArray() {
        String response = """
                Here are your subtasks:
                [{"title":"Read the chapter","description":"Read the chapter and note key terms.",
                  "priority":"LOW","durationMinutes":30,"guideSteps":["Read","List key terms"]}]
                """;

        PlannerDraft draft = service.parsePlannerDraft(response, fallbackDate);

        assertThat(draft.getDays()).hasSize(1);
        assertThat(draft.getDays().get(0).getDate()).isEqualTo(fallbackDate);
        assertThat(draft.getDays().get(0).getTasks().get(0).getTitle())
                .isEqualTo("Read the chapter");
    }

    @Test
    void preservesAssistantMessageAndUnwrapsTweakedPlan() {
        String response = """
                Updated as requested:
                {"draft":{"plan":{"days":[{"date":"2026-12-14","tasks":[
                  {"title":"Revise lecture notes","description":"Review the latest lecture notes.",
                   "priority":"LOW","durationMinutes":30,"guideSteps":["Review notes"]}
                ]}]}},"assistantMessage":"I shortened the session."}
                """;

        PlannerChatResponse result = service.parsePlannerChatResponse(response, fallbackDate);

        assertThat(result.assistantMessage()).isEqualTo("I shortened the session.");
        assertThat(result.draft().getDays()).hasSize(1);
        assertThat(result.draft().getDays().get(0).getTasks().get(0).getTitle())
                .isEqualTo("Revise lecture notes");
    }
}
