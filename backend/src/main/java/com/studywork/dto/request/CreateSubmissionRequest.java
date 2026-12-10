package com.studywork.dto.request;

import jakarta.validation.constraints.Size;

/**
 * POST /api/v1/submissions/assignment/{assignmentId} payload.
 * At least one of textResponse / fileUrl / externalLink must be present —
 * enforced in {@code SubmissionService} for a precise error message.
 */
public class CreateSubmissionRequest {

    private String textResponse;

    @Size(max = 1000, message = "File URL must be at most 1000 characters")
    private String fileUrl;

    @Size(max = 1000, message = "External link must be at most 1000 characters")
    private String externalLink;

    public CreateSubmissionRequest() {
    }

    public String getTextResponse() {
        return textResponse;
    }

    public void setTextResponse(String textResponse) {
        this.textResponse = textResponse;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public void setFileUrl(String fileUrl) {
        this.fileUrl = fileUrl;
    }

    public String getExternalLink() {
        return externalLink;
    }

    public void setExternalLink(String externalLink) {
        this.externalLink = externalLink;
    }

    /** True when at least one response field carries content. */
    public boolean hasAnyContent() {
        return isNotBlank(textResponse) || isNotBlank(fileUrl) || isNotBlank(externalLink);
    }

    private static boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}
