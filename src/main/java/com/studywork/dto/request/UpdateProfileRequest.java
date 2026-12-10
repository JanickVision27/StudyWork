package com.studywork.dto.request;

import jakarta.validation.constraints.Size;

/**
 * PUT /api/v1/auth/profile payload — only {@code name} is changeable here
 * (email is the login identity, password changes need their own flow;
 * assumption documented per spec "only name changeable").
 */
public class UpdateProfileRequest {

    @Size(max = 255, message = "Name must be at most 255 characters")
    private String name;

    public UpdateProfileRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
