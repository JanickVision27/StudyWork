package com.studywork.dto.request;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class PlannerChatRequest {
    @NotNull private JsonNode currentDraft;
    @NotBlank private String userMessage;
    public JsonNode getCurrentDraft() { return currentDraft; }
    public void setCurrentDraft(JsonNode currentDraft) { this.currentDraft = currentDraft; }
    public String getUserMessage() { return userMessage; }
    public void setUserMessage(String userMessage) { this.userMessage = userMessage; }
}
