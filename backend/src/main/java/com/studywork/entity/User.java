package com.studywork.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A platform user — a STUDENT, TEACHER, or configuration-provisioned ADMIN.
 * Maps to the {@code users} table created in {@code V1__create_users.sql}.
 *
 * <p>{@code toString}/{@code equals}/{@code hashCode} are implemented manually
 * (permitted by the spec) so that relationship fields are excluded and no
 * serialization/recursion loops can occur.</p>
 */
@Entity
@Table(name = "users", uniqueConstraints = @UniqueConstraint(columnNames = "email"))
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    /** BCrypt hash — never serialized (spec requirement). */
    @Column(name = "password", nullable = false, length = 255)
    @JsonIgnore
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    /** New public registrations are PENDING until an administrator approves them. */
    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.PENDING;

    /** Administrator-supplied explanation retained only for a rejected registration. */
    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Column(name = "is_email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "verification_otp", length = 6)
    @JsonIgnore
    private String verificationOtp;

    @Column(name = "otp_expiry_time")
    @JsonIgnore
    private LocalDateTime otpExpiryTime;

    /** 6-digit password-reset code (Brevo OTP); cleared after a successful reset. */
    @Column(name = "password_reset_otp", length = 6)
    @JsonIgnore
    private String passwordResetOtp;

    /** Expiry of {@link #passwordResetOtp} (10 minutes from issue). */
    @Column(name = "password_reset_expiry")
    @JsonIgnore
    private LocalDateTime passwordResetExpiry;

    @Column(name = "profile_image_url", length = 500)
    private String profileImageUrl;

    @Column(name = "reminder_preference_days", nullable = false)
    private int reminderPreferenceDays = 1;

    @Column(name="phone_number", length=40) private String phoneNumber;
    @Column(name="bio", columnDefinition="text") private String bio;
    @Column(name="date_of_birth") private LocalDate dateOfBirth;
    @Column(name="college_name") private String collegeName;
    @Column(name="department") private String department;
    @Column(name="roll_number") private String rollNumber;
    @Column(name="academic_year") private String academicYear;
    @Column(name="semester") private String semester;
    @Column(name="skills", columnDefinition="text") private String skills;
    @Column(name="employee_id") private String employeeId;
    @Column(name="designation") private String designation;
    @Column(name="qualification") private String qualification;
    @Column(name="specialization") private String specialization;
    @Column(name="years_of_experience") private Integer yearsOfExperience;
    @Column(name="subjects_taught", columnDefinition="text") private String subjectsTaught;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // ---------------------------------------------------------------------
    // Relationships (all LAZY; inverse sides ignored by Jackson to prevent
    // circular JSON — the API exposes DTOs only anyway).
    // ---------------------------------------------------------------------

    /** Classrooms taught by this user (inverse side of {@code Classroom.teacher}). */
    @OneToMany(mappedBy = "teacher")
    @JsonIgnore
    private List<Classroom> classrooms = new ArrayList<>();

    /** Classroom memberships of this user as a student (inverse of ClassMember.student). */
    @OneToMany(mappedBy = "student")
    @JsonIgnore
    private List<ClassMember> classMembers = new ArrayList<>();

    /** Study tasks owned by this user (inverse of StudyTask.student). */
    @OneToMany(mappedBy = "student")
    @JsonIgnore
    private List<StudyTask> studyTasks = new ArrayList<>();

    /** Study plans owned by this user (inverse of StudyPlan.student). */
    @OneToMany(mappedBy = "student")
    @JsonIgnore
    private List<StudyPlan> studyPlans = new ArrayList<>();

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // Manual implementations (no Lombok) — relationship fields excluded by design.

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User user)) {
            return false;
        }
        return id != null && id.equals(user.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "User{id=" + id + " , fullName='" + fullName + "', email='" + email
                + "', role=" + role + ", createdAt=" + createdAt + ", updatedAt=" + updatedAt + "}";
    }

    // Getters and setters

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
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

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public AccountStatus getAccountStatus() { return accountStatus; }
    public void setAccountStatus(AccountStatus accountStatus) {
        this.accountStatus = accountStatus == null ? AccountStatus.PENDING : accountStatus;
    }
    public boolean isApproved() { return accountStatus == AccountStatus.APPROVED; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public boolean isEmailVerified() { return emailVerified; }
    public void setEmailVerified(boolean emailVerified) { this.emailVerified = emailVerified; }
    public String getVerificationOtp() { return verificationOtp; }
    public void setVerificationOtp(String verificationOtp) { this.verificationOtp = verificationOtp; }
    public LocalDateTime getOtpExpiryTime() { return otpExpiryTime; }
    public void setOtpExpiryTime(LocalDateTime otpExpiryTime) { this.otpExpiryTime = otpExpiryTime; }
    public String getPasswordResetOtp() { return passwordResetOtp; }
    public void setPasswordResetOtp(String passwordResetOtp) { this.passwordResetOtp = passwordResetOtp; }
    public LocalDateTime getPasswordResetExpiry() { return passwordResetExpiry; }
    public void setPasswordResetExpiry(LocalDateTime passwordResetExpiry) { this.passwordResetExpiry = passwordResetExpiry; }
    public String getProfileImageUrl() { return profileImageUrl; }
    public void setProfileImageUrl(String profileImageUrl) { this.profileImageUrl = profileImageUrl; }
    public int getReminderPreferenceDays() { return reminderPreferenceDays; }
    public void setReminderPreferenceDays(int reminderPreferenceDays) { this.reminderPreferenceDays = reminderPreferenceDays; }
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

    public List<Classroom> getClassrooms() {
        return classrooms;
    }

    public void setClassrooms(List<Classroom> classrooms) {
        this.classrooms = classrooms;
    }

    public List<ClassMember> getClassMembers() {
        return classMembers;
    }

    public void setClassMembers(List<ClassMember> classMembers) {
        this.classMembers = classMembers;
    }

    public List<StudyTask> getStudyTasks() {
        return studyTasks;
    }

    public void setStudyTasks(List<StudyTask> studyTasks) {
        this.studyTasks = studyTasks;
    }

    public List<StudyPlan> getStudyPlans() {
        return studyPlans;
    }

    public void setStudyPlans(List<StudyPlan> studyPlans) {
        this.studyPlans = studyPlans;
    }
}
