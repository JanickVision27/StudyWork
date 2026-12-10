package com.studywork.dto.request;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * PUT /api/v1/feedback/{feedbackId} payload (original grading teacher only).
 */
public class UpdateFeedbackRequest {

    @NotNull(message = "Marks awarded are required")
    private BigDecimal marksAwarded;

    private String comments;

    public UpdateFeedbackRequest() {
    }

    public BigDecimal getMarksAwarded() {
        return marksAwarded;
    }

    public void setMarksAwarded(BigDecimal marksAwarded) {
        this.marksAwarded = marksAwarded;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }
}
