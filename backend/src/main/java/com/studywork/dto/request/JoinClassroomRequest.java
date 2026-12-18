package com.studywork.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** POST /api/v1/classrooms/join payload (STUDENT only). */
public class JoinClassroomRequest {

    @NotBlank(message = "Join code is required")
    @Size(min = 6, max = 40, message = "Join code must be 6 to 40 characters")
    private String joinCode;

    public JoinClassroomRequest() {
    }

    public String getJoinCode() {
        return joinCode;
    }

    public void setJoinCode(String joinCode) {
        this.joinCode = joinCode;
    }
}
