package com.studywork.exception;

import com.studywork.enums.AccountStatus;

/** Raised when valid credentials belong to an account awaiting or denied admin approval. */
public class AccountNotApprovedException extends RuntimeException {
    private final String email;
    private final AccountStatus accountStatus;
    private final String rejectionReason;

    public AccountNotApprovedException(String email, AccountStatus accountStatus) {
        this(email, accountStatus, null);
    }

    public AccountNotApprovedException(String email, AccountStatus accountStatus, String rejectionReason) {
        super(accountStatus == AccountStatus.REJECTED
                ? "This account was rejected by an administrator"
                : "This account is waiting for administrator approval");
        this.email = email;
        this.accountStatus = accountStatus == null ? AccountStatus.PENDING : accountStatus;
        this.rejectionReason = rejectionReason;
    }

    public String getEmail() { return email; }
    public AccountStatus getAccountStatus() { return accountStatus; }
    public String getRejectionReason() { return rejectionReason; }
}
