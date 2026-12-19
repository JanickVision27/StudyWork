package com.studywork.service;

import com.studywork.dto.response.NotificationResponse;
import com.studywork.dto.response.UnreadCountResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.Notification;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.NotificationRepository;
import com.studywork.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * In-app notification bell for classroom, grade, and registration events.
 *
 * <p>Everything is scoped to the authenticated user: foreign notifications
 * answer 404 (no existence leak). Notifications are written synchronously
 * inside the caller's transaction so a teacher never misses an alert for a
 * committed submission.</p>
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    /** GET /api/v1/notifications — newest first for the caller. */
    @Transactional(readOnly = true)
    public List<NotificationResponse> list(String email) {
        User user = requireUser(email);
        return notificationRepository
                .findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    /** GET /api/v1/notifications/unread-count — badge number. */
    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount(String email) {
        User user = requireUser(email);
        return new UnreadCountResponse(
                notificationRepository.countByUserIdAndReadFalse(user.getId()));
    }

    /** PATCH /api/v1/notifications/{id}/read — owner only. */
    @Transactional
    public NotificationResponse markRead(String email, UUID notificationId) {
        User user = requireUser(email);
        Notification notification = notificationRepository
                .findByUserIdAndId(user.getId(), notificationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Notification not found: " + notificationId));
        notification.setRead(true);
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    /** PATCH /api/v1/notifications/read-all — owner's whole inbox. */
    @Transactional
    public void markAllRead(String email) {
        User user = requireUser(email);
        List<Notification> unread =
                notificationRepository.findByUserIdAndReadFalse(user.getId());
        unread.forEach(notification -> notification.setRead(true));
        notificationRepository.saveAll(unread);
        log.debug("Marked {} notifications as read for {}", unread.size(), email);
    }

    /**
     * New-submission alert for the classroom teacher — called from
     * {@code SubmissionService#submitAssignment} inside the same transaction.
     * Never throws: a notification problem must not fail the submission.
     */
    public void notifyTeacherNewSubmission(User student, Assignment assignment) {
        try {
            if (student == null || assignment == null) return;
            Classroom classroom = assignment.getClassroom();
            if (classroom == null || classroom.getTeacher() == null) return;
            User teacher = classroom.getTeacher();
            if (teacher.getId() != null && teacher.getId().equals(student.getId())) return;

            Notification notification = new Notification();
            notification.setUser(teacher);
            notification.setTitle("New Submission Received");
            notification.setMessage(student.getFullName()
                    + " has submitted " + assignment.getTitle()
                    + " in " + classroom.getClassName() + ".");
            notification.setType("SUBMISSION");
            notification.setLinkUrl("/classrooms/" + classroom.getId()
                    + "/assignments/" + assignment.getId());
            notificationRepository.save(notification);
        } catch (RuntimeException ex) {
            log.warn("Could not create submission notification: {}", ex.getMessage());
        }
    }

    public void notifyStudentGrade(User student, Assignment assignment, String marks, boolean updated) {
        Notification alert = new Notification();
        alert.setUser(student);
        alert.setTitle(updated ? "Marks updated" : "Assignment graded");
        alert.setMessage(assignment.getTitle() + ": " + marks + " / " + assignment.getTotalMarks());
        alert.setType("GRADE");
        alert.setLinkUrl("/student/assignments/" + assignment.getId());
        notificationRepository.save(alert);
    }

    /** Create an admin's in-app alert for a first-time registration. */
    public void notifyAdminNewRegistration(User admin, User applicant) {
        Notification alert = new Notification();
        alert.setUser(admin);
        alert.setTitle("New registration for review");
        alert.setMessage(applicant.getFullName() + " (" + applicant.getEmail() + ") registered as "
                + applicant.getRole().name() + " and needs administrator review.");
        alert.setType("REGISTRATION");
        alert.setLinkUrl("/admin");
        notificationRepository.save(alert);
    }

    /** Create the applicant's in-app alert after an approval or rejection. */
    public void notifyRegistrationDecision(User user, AccountStatus decision, String rejectionReason) {
        if (decision != AccountStatus.APPROVED && decision != AccountStatus.REJECTED) {
            throw new IllegalArgumentException("A registration decision must be APPROVED or REJECTED");
        }
        boolean approved = decision == AccountStatus.APPROVED;
        Notification alert = new Notification();
        alert.setUser(user);
        alert.setTitle(approved ? "Registration approved" : "Registration rejected");
        alert.setMessage(approved
                ? "Your StudyWork registration was approved. You can now log in."
                : "Your StudyWork registration was rejected. Reason: "
                        + (rejectionReason == null ? "" : rejectionReason));
        alert.setType("REGISTRATION");
        alert.setLinkUrl("/login");
        notificationRepository.save(alert);
    }

    private User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: email=" + email));
    }
}
