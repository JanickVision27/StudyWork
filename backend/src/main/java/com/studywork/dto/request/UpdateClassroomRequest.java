package com.studywork.dto.request;

import jakarta.validation.constraints.Size;

/**
 * PUT /api/v1/classrooms/{id} payload — all fields optional; only provided
 * fields are applied (owner teacher only).
 */
public class UpdateClassroomRequest {

    @Size(max = 255, message = "Class name must be at most 255 characters")
    private String className;

    @jakarta.validation.constraints.Size(max = 150)
    private String subject;
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    private String description;

    /** Deactivate/reactivate the classroom (soft state, stored in DB). */
    private Boolean isActive;

    public UpdateClassroomRequest() {
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean active) {
        isActive = active;
    }
}
