package com.studywork.dto.ai;

import com.studywork.enums.StudyTaskPriority;

import java.math.BigDecimal;

/**
 * One AI-suggested task from an assignment breakdown (STEP 18). Suggestions
 * are returned to the student and only saved when explicitly selected —
 * never auto-saved.
 */
public class BreakdownTaskSuggestion {

    private String title;
    private String description;
    private StudyTaskPriority suggestedPriority;
    private BigDecimal estimatedHours;
    private Integer suggestedOrder;

    public BreakdownTaskSuggestion() {
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public StudyTaskPriority getSuggestedPriority() {
        return suggestedPriority;
    }

    public void setSuggestedPriority(StudyTaskPriority suggestedPriority) {
        this.suggestedPriority = suggestedPriority;
    }

    public BigDecimal getEstimatedHours() {
        return estimatedHours;
    }

    public void setEstimatedHours(BigDecimal estimatedHours) {
        this.estimatedHours = estimatedHours;
    }

    public Integer getSuggestedOrder() {
        return suggestedOrder;
    }

    public void setSuggestedOrder(Integer suggestedOrder) {
        this.suggestedOrder = suggestedOrder;
    }
}
