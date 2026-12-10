package com.studywork.dto.response;

import java.math.BigDecimal;

/** Dashboard entry: assignment title + awarded marks. */
public class DashboardGradeResponse {

    private String assignmentTitle;
    private BigDecimal marksAwarded;

    public DashboardGradeResponse() {
    }

    public DashboardGradeResponse(String assignmentTitle, BigDecimal marksAwarded) {
        this.assignmentTitle = assignmentTitle;
        this.marksAwarded = marksAwarded;
    }

    public String getAssignmentTitle() {
        return assignmentTitle;
    }

    public void setAssignmentTitle(String assignmentTitle) {
        this.assignmentTitle = assignmentTitle;
    }

    public BigDecimal getMarksAwarded() {
        return marksAwarded;
    }

    public void setMarksAwarded(BigDecimal marksAwarded) {
        this.marksAwarded = marksAwarded;
    }
}
