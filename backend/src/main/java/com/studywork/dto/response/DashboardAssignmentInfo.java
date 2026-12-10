package com.studywork.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

/** Teacher dashboard entry: one of the teacher's recent assignments. */
public class DashboardAssignmentInfo {

    private UUID id;
    private String title;
    private String status;
    private LocalDateTime dueDate;
    private String classroomName;

    public DashboardAssignmentInfo() {
    }

    public DashboardAssignmentInfo(UUID id, String title, String status,
                                   LocalDateTime dueDate, String classroomName) {
        this.id = id;
        this.title = title;
        this.status = status;
        this.dueDate = dueDate;
        this.classroomName = classroomName;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }

    public String getClassroomName() {
        return classroomName;
    }

    public void setClassroomName(String classroomName) {
        this.classroomName = classroomName;
    }
}
