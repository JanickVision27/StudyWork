package com.studywork.dto.request;
import jakarta.validation.constraints.NotNull;
public class ReminderPreferenceRequest {
    @NotNull private Integer daysBefore;
    public Integer getDaysBefore() { return daysBefore; }
    public void setDaysBefore(Integer daysBefore) { this.daysBefore = daysBefore; }
}
