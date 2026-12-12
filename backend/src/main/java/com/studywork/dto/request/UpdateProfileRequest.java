package com.studywork.dto.request;

import jakarta.validation.constraints.Size;
import com.studywork.exception.BadRequestException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * PUT /api/v1/auth/profile payload — only {@code name} is changeable here
 * (email is the login identity, password changes need their own flow;
 * assumption documented per spec "only name changeable").
 */
public class UpdateProfileRequest {

    @Size(max = 255, message = "Name must be at most 255 characters")
    private String name;
    private String phoneNumber, bio, collegeName, department, rollNumber, academicYear, semester, skills;
    private String employeeId, designation, qualification, specialization, subjectsTaught;
    private String dateOfBirth;
    private String yearsOfExperience;
    private boolean dateOfBirthProvided;
    private boolean yearsOfExperienceProvided;

    public UpdateProfileRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhoneNumber() { return phoneNumber; } public void setPhoneNumber(String v) { phoneNumber = v; }
    public String getBio() { return bio; } public void setBio(String v) { bio = v; }
    public String getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(String v) { dateOfBirth = v; dateOfBirthProvided = true; }
    public boolean isDateOfBirthProvided() { return dateOfBirthProvided; }
    public LocalDate parseDateOfBirth() {
        if (dateOfBirth == null || dateOfBirth.isBlank()) return null;
        try { return LocalDate.parse(dateOfBirth.trim()); }
        catch (DateTimeParseException ex) { throw new BadRequestException("dateOfBirth must use yyyy-MM-dd"); }
    }
    public String getCollegeName() { return collegeName; } public void setCollegeName(String v) { collegeName = v; }
    public String getDepartment() { return department; } public void setDepartment(String v) { department = v; }
    public String getRollNumber() { return rollNumber; } public void setRollNumber(String v) { rollNumber = v; }
    public String getAcademicYear() { return academicYear; } public void setAcademicYear(String v) { academicYear = v; }
    public String getSemester() { return semester; } public void setSemester(String v) { semester = v; }
    public String getSkills() { return skills; } public void setSkills(String v) { skills = v; }
    public String getEmployeeId() { return employeeId; } public void setEmployeeId(String v) { employeeId = v; }
    public String getDesignation() { return designation; } public void setDesignation(String v) { designation = v; }
    public String getQualification() { return qualification; } public void setQualification(String v) { qualification = v; }
    public String getSpecialization() { return specialization; } public void setSpecialization(String v) { specialization = v; }
    public String getYearsOfExperience() { return yearsOfExperience; }
    public void setYearsOfExperience(String v) { yearsOfExperience = v; yearsOfExperienceProvided = true; }
    public boolean isYearsOfExperienceProvided() { return yearsOfExperienceProvided; }
    public Integer parseYearsOfExperience() {
        if (yearsOfExperience == null || yearsOfExperience.isBlank()) return null;
        try { int value = Integer.parseInt(yearsOfExperience.trim()); if (value < 0) throw new NumberFormatException(); return value; }
        catch (NumberFormatException ex) { throw new BadRequestException("yearsOfExperience must be a non-negative integer"); }
    }
    public String getSubjectsTaught() { return subjectsTaught; } public void setSubjectsTaught(String v) { subjectsTaught = v; }
}
