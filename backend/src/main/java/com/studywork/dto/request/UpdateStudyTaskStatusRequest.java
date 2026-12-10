package com.studywork.dto.request;

import com.studywork.enums.StudyTaskStatus;
import jakarta.validation.constraints.NotNull;

/** PUT /api/v1/study-tasks/{id}/status payload. */
public class UpdateStudyTaskStatusRequest {

    @NotNull(message = "Status is required")
    private StudyTaskStatus status;

    public UpdateStudyTaskStatusRequest() {
    }

    public StudyTaskStatus getStatus() {
        return status;
    }

    public void setStatus(StudyTaskStatus status) {
        this.status = status;
    }
}
