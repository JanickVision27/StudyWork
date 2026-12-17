package com.studywork.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studywork.ai.AiResponseParser;
import com.studywork.dto.response.PlannerChatResponse;
import com.studywork.dto.response.PlannerDraft;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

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
