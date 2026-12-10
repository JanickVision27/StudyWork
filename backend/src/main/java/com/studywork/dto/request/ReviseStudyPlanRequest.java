package com.studywork.dto.request;

import jakarta.validation.constraints.NotBlank;

/** POST /api/v1/ai/study-plans/{id}/revise payload. */
public class ReviseStudyPlanRequest {

    @NotBlank(message = "Revision feedback is required")
    private String feedback;

    public ReviseStudyPlanRequest() {
    }

    public String getFeedback() {
        return feedback;
    }

    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }
}
