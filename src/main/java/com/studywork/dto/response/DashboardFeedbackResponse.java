package com.studywork.dto.response;

/** Dashboard entry: assignment title + teacher comments. */
public class DashboardFeedbackResponse {

    private String assignmentTitle;
    private String comments;

    public DashboardFeedbackResponse() {
    }

    public DashboardFeedbackResponse(String assignmentTitle, String comments) {
        this.assignmentTitle = assignmentTitle;
        this.comments = comments;
    }

    public String getAssignmentTitle() {
        return assignmentTitle;
    }

    public void setAssignmentTitle(String assignmentTitle) {
        this.assignmentTitle = assignmentTitle;
    }

    public String getComments() {
        return comments;
    }

    public void setComments(String comments) {
        this.comments = comments;
    }
}
