package com.studywork.dto.response;

import java.util.UUID;

/**
 * POST /api/v1/ai/study-tasks/{taskId}/guide payload — a Gemini-generated,
 * step-by-step "how to do this task" guide for one study subtask.
 */
public class TaskGuideResponse {

    private UUID taskId;
    private String guide;

    public TaskGuideResponse() {
    }

    public TaskGuideResponse(UUID taskId, String guide) {
        this.taskId = taskId;
        this.guide = guide;
    }

    public UUID getTaskId() {
        return taskId;
    }

    public void setTaskId(UUID taskId) {
        this.taskId = taskId;
    }

    public String getGuide() {
        return guide;
    }

    public void setGuide(String guide) {
        this.guide = guide;
    }
}
