package com.studywork.dto.ai;

import java.util.ArrayList;
import java.util.List;

/** Structured assignment breakdown (STEP 18): a list of task suggestions. */
public class AssignmentBreakdownResponse {

    private List<BreakdownTaskSuggestion> suggestions = new ArrayList<>();

    public AssignmentBreakdownResponse() {
    }

    public AssignmentBreakdownResponse(List<BreakdownTaskSuggestion> suggestions) {
        this.suggestions = suggestions != null ? suggestions : new ArrayList<>();
    }

    public List<BreakdownTaskSuggestion> getSuggestions() {
        return suggestions;
    }

    public void setSuggestions(List<BreakdownTaskSuggestion> suggestions) {
        this.suggestions = suggestions != null ? suggestions : new ArrayList<>();
    }
}
