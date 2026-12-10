package com.studywork.dto.request;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * POST /api/v1/feedback/{submissionId} payload (classroom teacher only).
 * marksAwarded must be >= 0 and <= assignment.totalMarks — enforced in
 * {@code FeedbackService}. AI never assigns grades (spec requirement).
 */
public class CreateFeedbackRequest {

    @NotNull(message = "Marks awarded are required")
    private BigDecimal marksAwarded;

    private String comments;

    public CreateFeedbackRequest() {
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
