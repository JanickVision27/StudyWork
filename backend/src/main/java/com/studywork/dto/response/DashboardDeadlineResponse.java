package com.studywork.dto.response;

import java.time.LocalDateTime;

/** Dashboard entry: assignment title + due date. */
public class DashboardDeadlineResponse {

    private String assignmentTitle;
    private LocalDateTime dueDate;

    public DashboardDeadlineResponse() {
    }

    public DashboardDeadlineResponse(String assignmentTitle, LocalDateTime dueDate) {
        this.assignmentTitle = assignmentTitle;
        this.dueDate = dueDate;
    }

    public String getAssignmentTitle() {
        return assignmentTitle;
    }

    public void setAssignmentTitle(String assignmentTitle) {
        this.assignmentTitle = assignmentTitle;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }
}
