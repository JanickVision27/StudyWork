package com.studywork.service;

import com.studywork.entity.Assignment;
import com.studywork.entity.ClassMember;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.SubmissionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class AssignmentReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(AssignmentReminderScheduler.class);
    private final ClassMemberRepository memberships;
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final EmailService emails;
    public AssignmentReminderScheduler(ClassMemberRepository memberships, AssignmentRepository assignments,
            SubmissionRepository submissions, EmailService emails) {
        this.memberships = memberships; this.assignments = assignments; this.submissions = submissions; this.emails = emails;
    }

    @Scheduled(cron = "${app.reminders.cron:0 0 8 * * ?}")
    @Transactional(readOnly = true)
    public void sendDueDateReminders() {
        LocalDate today = LocalDate.now();
        List<ClassMember> activeMembers = memberships.findByStatus(ClassMemberStatus.ACTIVE).stream()
                .filter(m -> m.getStatus() == ClassMemberStatus.ACTIVE && m.getStudent() != null
                        && m.getClassroom() != null && m.getClassroom().isActive()
                        && m.getStudent().getReminderPreferenceDays() > 0).toList();
        Set<UUID> classroomIds = activeMembers.stream().map(m -> m.getClassroom().getId()).collect(Collectors.toSet());
        if (classroomIds.isEmpty()) return;
        List<Assignment> published = assignments.findByClassroomIdInAndStatus(List.copyOf(classroomIds), AssignmentStatus.PUBLISHED);
        for (ClassMember membership : activeMembers) {
            User student = membership.getStudent();
            LocalDate reminderDate = today.plusDays(student.getReminderPreferenceDays());
            for (Assignment assignment : published) {
                if (assignment.getClassroom() == null
                        || !assignment.getClassroom().getId().equals(membership.getClassroom().getId())
                        || assignment.getDueDate() == null || !assignment.getDueDate().toLocalDate().equals(reminderDate)) continue;
                if (submissions.findByAssignmentIdAndStudentId(assignment.getId(), student.getId()).isPresent()) continue;
                try {
                    emails.sendAssignmentDueReminderEmail(student.getEmail(), student.getFullName(), assignment.getTitle(),
                            membership.getClassroom().getClassName(), assignment.getDueDate().toLocalDate().toString(),
                            student.getReminderPreferenceDays());
                } catch (Exception ex) {
                    log.warn("Unable to dispatch assignment reminder for assignment {}", assignment.getId());
                }
            }
        }
    }
}
