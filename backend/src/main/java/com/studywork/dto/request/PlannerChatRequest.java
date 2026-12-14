package com.studywork.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * POST /api/v1/study-plans/chat-modify payload:
 * {@code { currentDraft: Object, userPrompt: String }}.
 *
 * <p>The legacy field name {@code userMessage} is still accepted through
 * {@link JsonAlias} so older clients keep working; new clients should send
 * {@code userPrompt} (the natural-language modification command, e.g.
 * "Break all tasks into 30-minute intervals").</p>
 */
public class PlannerChatRequest {
    @NotNull private JsonNode currentDraft;
    @NotBlank(message = "userPrompt is required")
    @JsonAlias("userMessage")
    private String userPrompt;
    public JsonNode getCurrentDraft() { return currentDraft; }
    public void setCurrentDraft(JsonNode currentDraft) { this.currentDraft = currentDraft; }
    public String getUserPrompt() { return userPrompt; }
    public void setUserPrompt(String userPrompt) { this.userPrompt = userPrompt; }
}
