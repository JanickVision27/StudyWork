package com.studywork.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class EmailServiceTest {

    @Test
    void otpTemplateDoesNotTreatCssPercentagesAsFormatTokens() {
        EmailService emailService = new EmailService("", "", "StudyWork");

        assertDoesNotThrow(() -> emailService.sendOtpEmail("student@example.test", "A <Student>", "123456"));
    }
}
