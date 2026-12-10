package com.studywork.dto.ai;

import java.util.ArrayList;
import java.util.List;

/** Wrapper for the Gemini study-plan JSON: {@code {"items":[...]}}. */
public class AiPlanPayload {

    private List<AiPlanItemDto> items = new ArrayList<>();

    public AiPlanPayload() {
    }

    public List<AiPlanItemDto> getItems() {
        return items;
    }

    public void setItems(List<AiPlanItemDto> items) {
        this.items = items != null ? items : new ArrayList<>();
    }
}
