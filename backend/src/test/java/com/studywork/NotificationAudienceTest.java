package com.studywork;

import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.Notification;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.Role;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.NotificationRepository;
import com.studywork.repository.UserRepository;
import com.studywork.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NotificationAudienceTest {
    @Autowired UserRepository users;
    @Autowired NotificationRepository notifications;
    @Autowired NotificationService service;

    private User account(Role role) {
        User user = new User();
        user.setRole(role);
        user.setEmail(UUID.randomUUID() + "@example.test");
        user.setFullName(role.name());
        user.setPassword(UUID.randomUUID().toString());
        user.setAccountStatus(AccountStatus.APPROVED);
        user.setEmailVerified(true);
        return users.save(user);
    }

    private Notification alert(User recipient, String type) {
        Notification alert = new Notification();
        alert.setUser(recipient);
        alert.setType(type);
        alert.setTitle(type);
        return notifications.save(alert);
    }

    @Test
    void teacherCanReadSubmissionsButNotCurrentOrLegacyStudyReminders() {
        User teacher = account(Role.TEACHER);
        User student = account(Role.STUDENT);
        var legacy = alert(teacher, "STUDY_TASK_REMINDER");
        var misaddressed = alert(teacher, "STUDY_REMINDER");
        var owned = alert(student, "STUDY_REMINDER");
        Classroom room = new Classroom();
        room.setTeacher(teacher);
        room.setClassName("Math");
        room.setSubject("Mathematics");
        Assignment work = new Assignment();
        work.setClassroom(room);
        work.setTitle("Practice");
        service.notifyTeacherNewSubmission(student, work);
        String email = teacher.getEmail();
        assertThat(service.list(email)).extracting(n -> n.getType()).containsExactly("SUBMISSION");
        assertThat(service.unreadCount(email).getUnreadCount()).isEqualTo(1);
        service.markAllRead(email);
        assertThat(service.unreadCount(email).getUnreadCount()).isZero();
        for (var hidden : new Notification[]{legacy, misaddressed, owned}) {
            assertThat(hidden.isRead()).isFalse();
            assertThatThrownBy(() -> service.markRead(email, hidden.getId()))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void studentsCanOnlyReadTheirOwnInbox() {
        User owner = account(Role.STUDENT);
        User other = account(Role.STUDENT);
        var reminder = alert(owner, "STUDY_REMINDER");
        var grade = alert(owner, "GRADE");
        var foreign = alert(other, "STUDY_REMINDER");
        String email = owner.getEmail();
        assertThat(service.list(email)).extracting(n -> n.getId())
                .containsExactlyInAnyOrder(reminder.getId(), grade.getId());
        assertThat(service.unreadCount(email).getUnreadCount()).isEqualTo(2);
        service.markRead(email, reminder.getId());
        assertThat(service.unreadCount(email).getUnreadCount()).isEqualTo(1);
        service.markAllRead(email);
        assertThat(service.unreadCount(email).getUnreadCount()).isZero();
        assertThat(service.unreadCount(other.getEmail()).getUnreadCount()).isEqualTo(1);
        assertThatThrownBy(() -> service.markRead(email, foreign.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
