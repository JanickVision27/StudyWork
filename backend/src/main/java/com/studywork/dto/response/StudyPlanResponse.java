package com.studywork.dto.response;

import com.studywork.entity.StudyPlan;
import com.studywork.entity.StudyPlanItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Study plan with its scheduled items (owner view). */
public class StudyPlanResponse {

    private UUID id;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal availableHoursPerDay;
    private String status;
    private List<StudyPlanItemResponse> items = new ArrayList<>();

    public StudyPlanResponse() {
    }

    /** Maps a {@link StudyPlan} (and its loaded items) to its DTO. */
    public static StudyPlanResponse from(StudyPlan plan, List<StudyPlanItem> itemEntities) {
        StudyPlanResponse dto = new StudyPlanResponse();
        dto.id = plan.getId();
        dto.startDate = plan.getStartDate();
        dto.endDate = plan.getEndDate();
        dto.availableHoursPerDay = plan.getAvailableHoursPerDay();
        dto.status = plan.getStatus() != null ? plan.getStatus().name() : null;
        if (itemEntities != null) {
            dto.items = itemEntities.stream().map(StudyPlanItemResponse::from).toList();
        }
        return dto;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public BigDecimal getAvailableHoursPerDay() {
        return availableHoursPerDay;
    }

    public void setAvailableHoursPerDay(BigDecimal availableHoursPerDay) {
        this.availableHoursPerDay = availableHoursPerDay;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<StudyPlanItemResponse> getItems() {
        return items;
    }

    public void setItems(List<StudyPlanItemResponse> items) {
        this.items = items;
    }
}
