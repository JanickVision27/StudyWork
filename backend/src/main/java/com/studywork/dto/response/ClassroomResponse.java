package com.studywork.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.studywork.entity.Classroom;

import java.time.LocalDateTime;
import java.util.UUID;

/** Classroom representation (join code visible to members/owner). */
public class ClassroomResponse {

    private UUID id;
    private String teacherName;
    private String className;

    private String subject;
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    private String description;
    private String joinCode;
    private boolean isActive;
    private long memberCount;
    private LocalDateTime createdAt;

    public ClassroomResponse() {
    }

    /** Maps a {@link Classroom} with its member count (DTO-only policy). */
    public static ClassroomResponse from(Classroom classroom, long memberCount) {
        ClassroomResponse dto = new ClassroomResponse();
        dto.id = classroom.getId();
        dto.teacherName = classroom.getTeacher() != null
                ? classroom.getTeacher().getFullName() : null;
        dto.className = classroom.getClassName();
        dto.subject = classroom.getSubject();
        dto.description = classroom.getDescription();
        dto.joinCode = classroom.getJoinCode();
        dto.isActive = classroom.isActive();
        dto.memberCount = memberCount;
        dto.createdAt = classroom.getCreatedAt();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getTeacherName() {
        return teacherName;
    }

    public void setTeacherName(String teacherName) {
        this.teacherName = teacherName;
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

    public String getJoinCode() {
        return joinCode;
    }

    public void setJoinCode(String joinCode) {
        this.joinCode = joinCode;
    }

    // Jackson would default an is-getter to "active"; the API contract
    // specifies the field name isActive.
    @JsonProperty("isActive")
    public boolean isActive() {
        return isActive;
    }

    public void setActive(boolean active) {
        isActive = active;
    }

    public long getMemberCount() {
        return memberCount;
    }

    public void setMemberCount(long memberCount) {
        this.memberCount = memberCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
