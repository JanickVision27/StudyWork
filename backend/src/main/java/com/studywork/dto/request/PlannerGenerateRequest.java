package com.studywork.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public class PlannerGenerateRequest {
    private UUID assignmentId;
    /** Custom Subject / Self-Study mode — required when assignmentId is null. */
    private String customSubject;
    /** Optional focus note for the custom subject (topics, exams, weak areas). */
    private String customFocus;
    @NotNull private LocalDate startDate;
    @NotNull private LocalDate endDate;
    @NotNull @DecimalMin("0.25") @DecimalMax("24.0") private BigDecimal availableHoursPerDay;
    public UUID getAssignmentId() { return assignmentId; }
    public void setAssignmentId(UUID assignmentId) { this.assignmentId = assignmentId; }
    public String getCustomSubject() { return customSubject; }
    public void setCustomSubject(String customSubject) { this.customSubject = customSubject; }
    public String getCustomFocus() { return customFocus; }
    public void setCustomFocus(String customFocus) { this.customFocus = customFocus; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public BigDecimal getAvailableHoursPerDay() { return availableHoursPerDay; }
    public void setAvailableHoursPerDay(BigDecimal availableHoursPerDay) { this.availableHoursPerDay = availableHoursPerDay; }
}
