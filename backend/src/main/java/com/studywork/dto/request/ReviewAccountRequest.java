package com.studywork.dto.request;

import com.studywork.enums.AccountStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Administrator decision on a student or teacher portal account. */
public class ReviewAccountRequest {
    @NotNull(message = "Account status is required")
    private AccountStatus status;

    /** Required when status is REJECTED; ignored for an approval. */
    @Size(max = 1000, message = "Rejection reason must be at most 1000 characters")
    private String reason;

    public ReviewAccountRequest() {
    }

    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status = status; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
