package com.studywork.dto.ai;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Raw AI schedule item as returned by Gemini (STEP 19) — validated against
 * the database (task ownership, date window, daily hours) before anything
 * is persisted.
 */
public class AiPlanItemDto {

    private UUID taskId;
    private LocalDate scheduledDate;
    private BigDecimal allocatedHours;
    private String aiReason;

    public AiPlanItemDto() {
    }

    public UUID getTaskId() {
        return taskId;
    }

    public void setTaskId(UUID taskId) {
        this.taskId = taskId;
    }

    public LocalDate getScheduledDate() {
        return scheduledDate;
    }

    public void setScheduledDate(LocalDate scheduledDate) {
        this.scheduledDate = scheduledDate;
    }

    public BigDecimal getAllocatedHours() {
        return allocatedHours;
    }

    public void setAllocatedHours(BigDecimal allocatedHours) {
        this.allocatedHours = allocatedHours;
    }

    public String getAiReason() {
        return aiReason;
    }

    public void setAiReason(String aiReason) {
        this.aiReason = aiReason;
    }
}
