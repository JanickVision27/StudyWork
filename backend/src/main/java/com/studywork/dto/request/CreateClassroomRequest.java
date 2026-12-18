package com.studywork.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** POST /api/v1/classrooms payload (TEACHER only). */
public class CreateClassroomRequest {

    @NotBlank(message = "Class name is required")
    @Size(max = 255, message = "Class name must be at most 255 characters")
    private String className;

    @NotBlank(message = "Subject is required")
    @Size(max = 150, message = "Subject must be at most 150 characters")
    private String subject;
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    /** Optional long-form description (TEXT column, no length cap). */
    private String description;

    public CreateClassroomRequest() {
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
}
