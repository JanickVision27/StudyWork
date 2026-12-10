package com.studywork.dto.request;

import com.studywork.dto.ai.BreakdownTaskSuggestion;
import jakarta.validation.constraints.NotEmpty;

import java.util.ArrayList;
import java.util.List;

/**
 * POST /api/v1/ai/assignments/{id}/breakdown/tasks payload — the student's
 * SELECTED suggestions only (nothing is ever auto-saved).
 */
public class SaveBreakdownTasksRequest {

    @NotEmpty(message = "Select at least one suggestion to save")
    private List<BreakdownTaskSuggestion> suggestions = new ArrayList<>();

    public SaveBreakdownTasksRequest() {
    }

    public List<BreakdownTaskSuggestion> getSuggestions() {
        return suggestions;
    }

    public void setSuggestions(List<BreakdownTaskSuggestion> suggestions) {
        this.suggestions = suggestions != null ? suggestions : new ArrayList<>();
    }
}
