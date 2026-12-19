package com.studywork.service;

import com.studywork.enums.AccountStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import org.springframework.web.client.RestClientResponseException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.UUID;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.List;
import java.util.Map;

@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final RestClient client;
    private final String apiKey;
    private final String senderEmail;
    private final String senderName;
    private final String frontendUrl;

    @Autowired
    public EmailService(@Value("${brevo.api-key:}") String apiKey,
                        @Value("${brevo.sender-email:}") String senderEmail,
                        @Value("${brevo.sender-name:StudyWork}") String senderName,
                        @Value("${app.frontend.url:http://localhost:5173}") String frontendUrl) {
        this(apiKey, senderEmail, senderName, frontendUrl, builder());
    }

    private static RestClient.Builder builder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        return RestClient.builder().requestFactory(factory);
    }

    EmailService(String apiKey, String senderEmail, String senderName, String frontendUrl,
                 RestClient.Builder builder) {
        this.client = builder.baseUrl("https://api.brevo.com/v3/smtp/email").build();
        this.apiKey = apiKey;
        this.senderEmail = senderEmail;
        this.senderName = senderName;
        this.frontendUrl = frontendUrl == null || frontendUrl.isBlank()
                ? "http://localhost:5173" : frontendUrl;
    }

    /** Convenience constructor (unit tests / legacy call sites). */
    public EmailService(String apiKey, String senderEmail, String senderName) {
        this(apiKey, senderEmail, senderName, "http://localhost:5173");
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
                StudyWork Academic Assignment Platform &bull; TalentSprint<br>This is an automated message. Please do not reply directly to this email.</td></tr>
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

    /**
     * Password-reset OTP (forgot-password flow) — professional, secure HTML
     * template with a styled 6-digit code that is valid for 10 minutes.
     */
    @Async
    public void sendPasswordResetOtpEmail(String toEmail, String name, String otp) {
        String spacedOtp = otp == null ? "" : String.join(" ", otp.split(""));
        String html = shell(
                "Reset Your Password",
                """
                <p style="margin:0 0 12px;font-size:16px">Hello, {{name}}</p>
                <p style="margin:0 0 24px;color:#475569;font-size:15px;line-height:1.65">We received a request to reset the password for your StudyWork account. Use the secure code below to choose a new password:</p>
                <div style="padding:23px 12px 18px;text-align:center;background:#ecfdf5;border:2px dashed #10b981;border-radius:12px">
                <div style="font-family:'Courier New',monospace;font-size:32px;font-weight:700;letter-spacing:8px;color:#065f46">{{otp}}</div>
                <p style="margin:13px 0 0;color:#475569;font-size:12px">&#9201; Valid for 10 minutes. This code can only be used once.</p></div>
                <div style="margin-top:22px;padding:14px 16px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px;color:#475569;font-size:13px;line-height:1.6">&#128274; For your security, never share this code with anyone. StudyWork staff will never ask for it.</div>
                <div style="margin-top:14px;padding:14px 16px;background:#fef2f2;border:1px solid #fecaca;border-radius:10px;color:#991b1b;font-size:13px;line-height:1.6">If you did not request a password reset, you can safely ignore this email &mdash; your password stays unchanged.</div>
                """,
                "{{name}}", escape(name)).replace("{{otp}}", escape(spacedOtp));
        send(toEmail, "Your StudyWork password reset code", html);
    }

    /**
     * Student submission confirmation — sent right after a successful
     * {@code POST /api/v1/submissions/...} so the student has a receipt.
     */
    @Async
    public void sendSubmissionConfirmationEmail(String studentEmail, String studentName, String assignmentTitle,
            String classroomName, String submissionTime, String fileName) {
        String fileLine = fileName == null || fileName.isBlank()
                ? "<p style=\"margin:8px 0 0;color:#475569;font-size:14px\">Submission: written response</p>"
                : "<p style=\"margin:8px 0 0;color:#475569;font-size:14px\">File: <b>" + escape(fileName) + "</b></p>";
        String html = shell(
                "Submission Received",
                """
                <p style="margin:0 0 12px;font-size:16px">Hi {{name}},</p>
                <div style="display:inline-block;margin:0 0 18px;padding:6px 14px;background:#ecfdf5;border-radius:999px;color:#047857;font-size:13px;font-weight:700">&#10003; SUBMISSION CONFIRMED</div>
                <p style="margin:0 0 6px;color:#334155;font-size:15px;line-height:1.7">We received your submission for <b>{{assignment}}</b> in <b>{{classroom}}</b> on <b>{{time}}</b>. Your teacher has been notified.</p>
                {{fileLine}}
                <div style="margin-top:22px;padding:14px 16px;background:#eef2ff;border:1px solid #c7d2fe;border-radius:10px;color:#4338ca;font-size:13px;line-height:1.6">&#128221; You can review or resubmit your work anytime before the deadline from the assignment page.</div>
                """,
                "{{name}}", escape(studentName))
                .replace("{{assignment}}", escape(assignmentTitle))
                .replace("{{classroom}}", escape(classroomName))
                .replace("{{time}}", escape(submissionTime))
                .replace("{{fileLine}}", fileLine);
        send(toEmailSafe(studentEmail), "Submission received: " + assignmentTitle, html);
    }

    /** Never email about a submission or grade that was rolled back. */
    static void afterCommit(Runnable dispatch) {
        Runnable safe = () -> {
            try { dispatch.run(); }
            catch (RuntimeException ex) { log.warn("Email dispatch failed: {}", ex.getClass().getSimpleName()); }
        };
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            safe.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { safe.run(); }
        });
    }

    @Async
    public void sendTeacherSubmissionEmail(String recipient, String student, String title, String room, UUID id) {
        String url = frontendUrl.replaceFirst("/+$", "") + "/teacher/assignments/" + id + "/submissions";
        send(recipient, "New assignment submission", shell("New submission",
                "<p>" + escape(student) + " submitted <strong>" + escape(title) + "</strong> in "
                        + escape(room) + ".</p><a href=\"" + escape(url) + "\">Review submissions</a>"));
    }

    @Async
    public void sendGradePublishedEmail(String studentEmail, String studentName, String assignmentTitle,
            String classroomName, BigDecimal score, BigDecimal maxScore, String feedback, boolean updated) {
        int percent = maxScore.signum() > 0 ? (int) Math.round(score.doubleValue() * 100.0 / maxScore.doubleValue()) : 0;
        String tone = percent >= 70 ? "#047857" : percent >= 40 ? "#b45309" : "#b91c1c";
        String toneBg = percent >= 70 ? "#ecfdf5" : percent >= 40 ? "#fffbeb" : "#fef2f2";
        String html = shell(
                updated ? "Your marks have been updated" : "Your Grade Is Ready",
                """
                <p style="margin:0 0 12px;font-size:16px">Hi {{name}},</p>
                <p style="margin:0 0 20px;color:#334155;font-size:15px;line-height:1.7">Your teacher has {{action}} the grade for <b>{{assignment}}</b> in <b>{{classroom}}</b>.</p>
                <div style="text-align:center;padding:26px 16px;background:{{toneBg}};border:1px solid #e2e8f0;border-radius:14px">
                <div style="font-size:13px;font-weight:600;letter-spacing:1.5px;color:#64748b;text-transform:uppercase">Score</div>
                <div style="font-family:'Courier New',monospace;font-size:40px;font-weight:700;color:{{tone}};margin-top:6px">{{score}} / {{max}}</div>
                <div style="font-size:15px;font-weight:600;color:{{tone}};margin-top:4px">{{percent}}%</div>
                </div>
                <div style="margin-top:20px;padding:16px 18px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px">
                <div style="font-size:13px;font-weight:700;color:#0f172a;margin-bottom:6px">&#128172; Teacher remarks</div>
                <div style="color:#475569;font-size:14px;line-height:1.7;white-space:pre-wrap">{{feedback}}</div>
                </div>
                <div style="margin-top:24px;text-align:center">
                <a href="{{appUrl}}" style="display:inline-block;padding:12px 26px;background:#4f46e5;color:#ffffff;text-decoration:none;border-radius:10px;font-size:14px;font-weight:700">View Full Evaluation</a>
                </div>
                """,
                "{{name}}", escape(studentName))
                .replace("{{action}}", updated ? "updated" : "published")
                .replace("{{assignment}}", escape(assignmentTitle))
                .replace("{{classroom}}", escape(classroomName))
                .replace("{{score}}", String.valueOf(score))
                .replace("{{max}}", String.valueOf(maxScore))
                .replace("{{percent}}", String.valueOf(percent))
                .replace("{{tone}}", tone)
                .replace("{{toneBg}}", toneBg)
                .replace("{{feedback}}", escape(feedback == null || feedback.isBlank() ? "No remarks were added." : feedback))
                .replace("{{appUrl}}", escape(frontendUrl.replaceFirst("/+$", "") + "/student/submissions"));
        send(toEmailSafe(studentEmail), (updated ? "Marks updated: " : "Grade published: ") + assignmentTitle, html);
    }

    /** Sends a registration decision after the surrounding transaction commits. */
    @Async
    public void sendRegistrationDecisionEmail(
            String toEmail, String name, AccountStatus decision, String rejectionReason) {
        if (decision != AccountStatus.APPROVED && decision != AccountStatus.REJECTED) {
            throw new IllegalArgumentException("A registration decision must be APPROVED or REJECTED");
        }
        boolean approved = decision == AccountStatus.APPROVED;
        String explanation = approved
                ? "You can now sign in and use your StudyWork student or teacher account."
                : "An administrator rejected your registration. Reason: " + escape(rejectionReason);
        String html = shell(
                approved ? "Registration approved" : "Registration decision",
                "<p style=\"margin:0 0 12px;font-size:16px\">Hello, " + escape(name) + ",</p>"
                        + "<p style=\"margin:0 0 20px;color:#334155;font-size:15px;line-height:1.7\">"
                        + "Your StudyWork registration was <strong>"
                        + (approved ? "approved" : "not approved") + "</strong>.</p>"
                        + "<p style=\"margin:0;color:#475569;font-size:15px;line-height:1.7\">"
                        + explanation + "</p>");
        send(toEmailSafe(toEmail),
                approved ? "StudyWork registration approved" : "StudyWork registration decision",
                html);
    }

    /** Notify an administrator that a first-time registration needs review. */
    @Async
    public void sendNewRegistrationAdminEmail(
            String adminEmail, String adminName, String applicantName,
            String applicantEmail, String applicantRole) {
        String reviewUrl = frontendUrl.replaceFirst("/+$", "") + "/admin";
        String html = shell(
                "New registration for review",
                "<p style=\"margin:0 0 12px;font-size:16px\">Hello, " + escape(adminName) + ",</p>"
                        + "<p style=\"margin:0 0 16px;color:#334155;font-size:15px;line-height:1.7\">"
                        + "<strong>" + escape(applicantName) + "</strong> ("
                        + escape(applicantEmail) + ") registered as <strong>"
                        + escape(applicantRole) + "</strong> and needs administrator review.</p>"
                        + "<p style=\"margin:0 0 20px;color:#475569;font-size:15px;line-height:1.7\">"
                        + "Open the admin portal to verify the applicant's details and approve or reject the registration.</p>"
                        + "<p style=\"margin:0\"><a href=\"" + escape(reviewUrl)
                        + "\">Review registration in the admin portal</a></p>");
        send(toEmailSafe(adminEmail), "New StudyWork registration for review", html);
    }

    /** Branded StudyWork shell (header + footer) around a body fragment. */
    private String shell(String heading, String body, String... rawReplacements) {
        String filled = body;
        for (int i = 0; i + 1 < rawReplacements.length; i += 2) {
            filled = filled.replace(rawReplacements[i], rawReplacements[i + 1]);
        }
        String html = """
                <!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>@media(max-width:600px){.container{width:100%!important}.pad{padding:24px!important}}</style>
                </head><body style="margin:0;background:#f8fafc;font-family:Arial,Helvetica,sans-serif;color:#0f172a">
                <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:#f8fafc;padding:32px 12px"><tr><td align="center">
                <table role="presentation" class="container" width="560" cellspacing="0" cellpadding="0" style="width:100%;max-width:560px;background:#fff;border:1px solid #e2e8f0;border-radius:16px;overflow:hidden;box-shadow:0 8px 28px rgba(15,23,42,.08)">
                <tr><td style="padding:25px 32px;background:linear-gradient(120deg,#4f46e5,#3730a3);color:#fff;font-size:18px;font-weight:700">&#127891; StudyWork <span style="font-size:13px;font-weight:400;opacity:.9">Academic Platform</span></td></tr>
                <tr><td class="pad" style="padding:36px 40px 28px"><h1 style="margin:0 0 18px;font-size:25px;line-height:1.25;color:#0f172a">HEADING</h1>
                BODY
                </td></tr><tr><td style="padding:20px 32px;background:#f8fafc;border-top:1px solid #e2e8f0;text-align:center;color:#64748b;font-size:11px;line-height:1.7">
                StudyWork Academic Assignment Platform &bull; TalentSprint<br>This is an automated message. Please do not reply directly to this email.</td></tr>
                </table></td></tr></table></body></html>
                """;
        return html.replace("HEADING", heading).replace("BODY", filled);
    }

    private String toEmailSafe(String email) {
        return email == null ? "" : email;
    }

    public enum Delivery { ACCEPTED, RETRY, STOP }

    // Synchronous: the scheduler needs the provider result before acknowledging delivery.
    public Delivery sendStudyTaskReminder(String to, String title, LocalDate date,
                                          BigDecimal hours, UUID key) {
        if (to == null || !to.matches("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+")) {
            return Delivery.STOP;
        }
        String duration = hours != null && hours.signum() > 0
                ? "<p>Duration: " + hours.multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP)
                    + " minutes</p>" : "";
        String link = frontendUrl.replaceFirst("/+$", "") + "/student/plans";
        String html = shell("Study task reminder", "<p><strong>" + escape(title)
                + "</strong></p><p>Scheduled for " + date + "</p>" + duration
                + "<p><a href=\"" + escape(link) + "\">Open your study planner</a></p>");
        return send(to, "StudyWork study reminder for " + date, html, key);
    }

    private void send(String to, String subject, String html) {
        send(to, subject, html, null);
    }

    private Delivery send(String to, String subject, String html, UUID key) {
        if (apiKey == null || apiKey.isBlank() || senderEmail == null || senderEmail.isBlank()) {
            log.warn("Brevo is not configured; email not sent");
            return Delivery.RETRY;
        }
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("sender", Map.of("name", senderName, "email", senderEmail));
            payload.put("to", List.of(Map.of("email", to)));
            payload.put("subject", subject);
            payload.put("htmlContent", html);
            if (key != null) payload.put("headers", Map.of("idempotencyKey", key.toString()));
            var response = client.post().header("api-key", apiKey).contentType(MediaType.APPLICATION_JSON)
                    .body(payload).retrieve().toBodilessEntity();
            return response.getStatusCode().is2xxSuccessful() ? Delivery.ACCEPTED : Delivery.STOP;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            log.warn("Brevo rejected email: HTTP {}", status);
            return status == 408 || status == 429 || status >= 500 ? Delivery.RETRY : Delivery.STOP;
        } catch (Exception ex) {
            log.warn("Brevo delivery failed: {}", ex.getClass().getSimpleName());
            return Delivery.RETRY;
        }
    }

    private String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
