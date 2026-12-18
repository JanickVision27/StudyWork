package com.studywork.dto.response;

import com.studywork.entity.User;

import java.time.LocalDateTime;
import java.util.UUID;
import java.time.LocalDate;

/**
 * Safe user representation returned by auth endpoints — never exposes the
 * password hash.
 */
public class UserResponse {

    private UUID id;
    private String name;
    private String email;
    private String role;
    private String accountStatus;
    private String rejectionReason;
    private boolean emailVerified;
    private String profileImageUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String phoneNumber, bio, collegeName, department, rollNumber, academicYear, semester, skills;
    private String employeeId, designation, qualification, specialization, subjectsTaught;
    private LocalDate dateOfBirth;
    private Integer yearsOfExperience;

    public UserResponse() {
    }

    /** Maps a {@link User} entity to its DTO (DTO-only policy). */
    public static UserResponse from(User user) {
        UserResponse dto = new UserResponse();
        dto.id = user.getId();
        dto.name = user.getFullName();
        dto.email = user.getEmail();
        dto.role = user.getRole() != null ? user.getRole().name() : null;
        dto.accountStatus = user.getAccountStatus() != null ? user.getAccountStatus().name() : null;
        dto.rejectionReason = user.getRejectionReason();
        dto.emailVerified = user.isEmailVerified();
        dto.profileImageUrl = user.getProfileImageUrl();
        dto.createdAt = user.getCreatedAt();
        dto.updatedAt = user.getUpdatedAt();
        dto.phoneNumber=user.getPhoneNumber(); dto.bio=user.getBio(); dto.dateOfBirth=user.getDateOfBirth();
        dto.collegeName=user.getCollegeName(); dto.department=user.getDepartment(); dto.rollNumber=user.getRollNumber();
        dto.academicYear=user.getAcademicYear(); dto.semester=user.getSemester(); dto.skills=user.getSkills();
        dto.employeeId=user.getEmployeeId(); dto.designation=user.getDesignation(); dto.qualification=user.getQualification();
        dto.specialization=user.getSpecialization(); dto.yearsOfExperience=user.getYearsOfExperience(); dto.subjectsTaught=user.getSubjectsTaught();
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getAccountStatus() { return accountStatus; }
    public void setAccountStatus(String accountStatus) { this.accountStatus = accountStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }

    public String getProfileImageUrl() { return profileImageUrl; }
    public void setProfileImageUrl(String profileImageUrl) { this.profileImageUrl = profileImageUrl; }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
    public String getPhoneNumber(){return phoneNumber;} public void setPhoneNumber(String v){phoneNumber=v;}
    public String getBio(){return bio;} public void setBio(String v){bio=v;}
    public LocalDate getDateOfBirth(){return dateOfBirth;} public void setDateOfBirth(LocalDate v){dateOfBirth=v;}
    public String getCollegeName(){return collegeName;} public void setCollegeName(String v){collegeName=v;}
    public String getDepartment(){return department;} public void setDepartment(String v){department=v;}
    public String getRollNumber(){return rollNumber;} public void setRollNumber(String v){rollNumber=v;}
    public String getAcademicYear(){return academicYear;} public void setAcademicYear(String v){academicYear=v;}
    public String getSemester(){return semester;} public void setSemester(String v){semester=v;}
    public String getSkills(){return skills;} public void setSkills(String v){skills=v;}
    public String getEmployeeId(){return employeeId;} public void setEmployeeId(String v){employeeId=v;}
    public String getDesignation(){return designation;} public void setDesignation(String v){designation=v;}
    public String getQualification(){return qualification;} public void setQualification(String v){qualification=v;}
    public String getSpecialization(){return specialization;} public void setSpecialization(String v){specialization=v;}
    public Integer getYearsOfExperience(){return yearsOfExperience;} public void setYearsOfExperience(Integer v){yearsOfExperience=v;}
    public String getSubjectsTaught(){return subjectsTaught;} public void setSubjectsTaught(String v){subjectsTaught=v;}
}
