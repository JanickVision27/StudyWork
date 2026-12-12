package com.studywork.exception;

public class EmailNotVerifiedException extends RuntimeException {
    private final String email;
    public EmailNotVerifiedException(String email) {
        super("Email not verified");
        this.email = email;
    }
    public String getEmail() { return email; }
}
