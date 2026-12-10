package com.studywork.dto.response;

import com.studywork.entity.ClassMember;

import java.time.LocalDateTime;
import java.util.UUID;

/** Classroom member list entry (owner view). */
public class ClassMemberResponse {

    private UUID studentId;
    private String fullName;
    private String email;
    private LocalDateTime joinedAt;
    private String status;

    public ClassMemberResponse() {
    }

    /** Maps a {@link ClassMember} to its DTO (DTO-only policy). */
    public static ClassMemberResponse from(ClassMember member) {
        ClassMemberResponse dto = new ClassMemberResponse();
        if (member.getStudent() != null) {
            dto.studentId = member.getStudent().getId();
            dto.fullName = member.getStudent().getFullName();
            dto.email = member.getStudent().getEmail();
        }
        dto.joinedAt = member.getJoinedAt();
        dto.status = member.getStatus() != null ? member.getStatus().name() : null;
        return dto;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public void setStudentId(UUID studentId) {
        this.studentId = studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(LocalDateTime joinedAt) {
        this.joinedAt = joinedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
