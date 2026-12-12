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
        String spacedOtp = otp == null ? "" : String.join(" ", otp.split(""));
        String html = """
                <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>@media(max-width:600px){.container{width:100%!important}.pad{padding:24px!important}.code{font-size:27px!important;letter-spacing:5px!important}}</style>
                </head><body style="margin:0;background:#f8fafc;font-family:Arial,Helvetica,sans-serif;color:#0f172a">
                <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#f8fafc;padding:32px 12px"><tr><td align="center">
                <table role="presentation" class="container" width="560" cellspacing="0" cellpadding="0" style="width:100%;max-width:560px;background:#fff;border:1px solid #e2e8f0;border-radius:16px;overflow:hidden;box-shadow:0 8px 28px rgba(15,23,42,.08)">
                <tr><td style="padding:25px 32px;background:linear-gradient(120deg,#4f46e5,#3730a3);color:#fff;font-size:18px;font-weight:700">&#127891; StudyWork <span style="font-size:13px;font-weight:400;opacity:.9">Academic Platform</span></td></tr>
                <tr><td class="pad" style="padding:36px 40px 28px"><h1 style="margin:0 0 18px;font-size:25px;line-height:1.25;color:#0f172a">Verify Your Email Address</h1>
                <p style="margin:0 0 12px;font-size:16px">Hello, {{name}}</p>
                <p style="margin:0 0 24px;color:#475569;font-size:15px;line-height:1.65">Use the verification code below to complete your registration and secure your StudyWork account.</p>
                <div style="padding:23px 12px 18px;text-align:center;background:#eef2ff;border:2px dashed #6366f1;border-radius:12px">
                <div class="code" style="font-family:'Courier New',monospace;font-size:32px;font-weight:700;letter-spacing:8px;color:#312e81">{{otp}}</div>
                <p style="margin:13px 0 0;color:#475569;font-size:12px">&#9201; Valid for 10 minutes. Do not share this code with anyone.</p></div>
                <div style="margin-top:22px;padding:14px 16px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px;color:#475569;font-size:13px;line-height:1.6">&#128274; If you did not request this verification, you can safely ignore this email.</div>
                </td></tr><tr><td style="padding:20px 32px;background:#f8fafc;border-top:1px solid #e2e8f0;text-align:center;color:#64748b;font-size:11px;line-height:1.7">
                StudyWork Academic Assignment Platform &bull; TalentSprint<br>This is an automated security message. Please do not reply directly to this email.</td></tr>
                </table></td></tr></table></body></html>
                """.replace("{{name}}", escape(name)).replace("{{otp}}", escape(spacedOtp));
        send(toEmail, "Verify your StudyWork email", html);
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
