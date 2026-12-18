package com.studywork.dto.request;

import com.studywork.enums.AccountStatus;
import jakarta.validation.constraints.NotNull;

/** Administrator decision on a student or teacher portal account. */
public class ReviewAccountRequest {
    @NotNull(message = "Account status is required")
    private AccountStatus status;

    public ReviewAccountRequest() {
    }

    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status = status; }
}
