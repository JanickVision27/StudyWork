package com.studywork.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final RestClient client;
    private final String apiKey;
    private final String senderEmail;
    private final String senderName;

    public EmailService(@Value("${brevo.api-key:}") String apiKey,
                        @Value("${brevo.sender-email:}") String senderEmail,
                        @Value("${brevo.sender-name:StudyWork}") String senderName) {
        this.client = RestClient.builder().baseUrl("https://api.brevo.com/v3/smtp/email").build();
        this.apiKey = apiKey;
        this.senderEmail = senderEmail;
        this.senderName = senderName;
    }

    @Async
    public void sendOtpEmail(String toEmail, String name, String otp) {
        send(toEmail, "Verify your StudyWork email", "<h1>Welcome to StudyWork</h1><p>Hi "
                + escape(name) + ", use this code to verify your email:</p><div style='font-size:36px;font-weight:bold;letter-spacing:10px;padding:20px;background:#f1f5f9'>"
                + escape(otp) + "</div><p>This code expires in 10 minutes.</p>");
    }

    @Async
    public void sendAssignmentPublishedEmail(String toEmail, String studentName, String classroomName,
            String assignmentTitle, String dueDate, Integer maxScore, String description) {
        send(toEmail, "New assignment in " + classroomName, "<h1>New assignment posted</h1><p>Hi "
                + escape(studentName) + ", a new assignment is available in <b>" + escape(classroomName)
                + "</b>.</p><h2>" + escape(assignmentTitle) + "</h2><p>Due: " + escape(dueDate)
                + "<br>Maximum score: " + maxScore + "</p><p>" + escape(description) + "</p>");
    }

    @Async
    public void sendAssignmentDueReminderEmail(String toEmail, String studentName, String assignmentTitle,
            String classroomName, String dueDate, int daysRemaining) {
        String when = daysRemaining == 0 ? "today" : "in " + daysRemaining + " day" + (daysRemaining == 1 ? "" : "s");
        send(toEmail, "Reminder: " + assignmentTitle + " is due " + when,
                "<h1>Assignment deadline reminder</h1><p>Hi " + escape(studentName)
                + ", this is a reminder that <b>" + escape(assignmentTitle) + "</b> in <b>"
                + escape(classroomName) + "</b> is due " + escape(when) + " (" + escape(dueDate)
                + ").</p><p>Open StudyWork to review the instructions and submit your work.</p>");
    }

    private void send(String to, String subject, String html) {
        if (apiKey.isBlank() || senderEmail.isBlank()) {
            log.warn("Brevo is not configured; email to {} was not sent", to);
            return;
        }
        try {
            client.post().header("api-key", apiKey).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sender", Map.of("name", senderName, "email", senderEmail),
                            "to", List.of(Map.of("email", to)), "subject", subject, "htmlContent", html))
                    .retrieve().toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Brevo email delivery failed for {}: {}", to, ex.getMessage());
        }
    }

    private String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
