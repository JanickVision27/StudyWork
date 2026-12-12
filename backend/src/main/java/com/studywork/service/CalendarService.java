package com.studywork.service;

import com.studywork.dto.response.CalendarEventResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.StudyTask;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CalendarService {
    private final UserRepository users;
    private final AssignmentRepository assignments;
    private final ClassMemberRepository memberships;
    private final StudyTaskRepository tasks;
    public CalendarService(UserRepository users, AssignmentRepository assignments,
            ClassMemberRepository memberships, StudyTaskRepository tasks) {
        this.users = users; this.assignments = assignments; this.memberships = memberships; this.tasks = tasks;
    }
    @Transactional(readOnly = true)
    public List<CalendarEventResponse> events(String email, LocalDate start, LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) throw new BadRequestException("Provide a valid calendar date range");
        User student = users.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (student.getRole() != Role.STUDENT) throw new ForbiddenException("Study calendar is for students");
        Set<UUID> classroomIds = memberships.findByStudentId(student.getId()).stream()
                .filter(m -> m.getStatus() == ClassMemberStatus.ACTIVE && m.getClassroom() != null && m.getClassroom().isActive())
                .map(m -> m.getClassroom().getId()).collect(Collectors.toSet());
        List<CalendarEventResponse> result = new ArrayList<>();
        if (!classroomIds.isEmpty()) {
            assignments.findByClassroomIdInAndStatus(new ArrayList<>(classroomIds), AssignmentStatus.PUBLISHED).stream()
                    .filter(a -> a.getDueDate() != null && !a.getDueDate().toLocalDate().isBefore(start) && !a.getDueDate().toLocalDate().isAfter(end))
                    .map(this::assignmentEvent).forEach(result::add);
        }
        tasks.findByStudentId(student.getId()).stream().filter(t -> t.getDueDate() != null)
                .filter(t -> t.getStatus() != com.studywork.enums.StudyTaskStatus.CANCELLED)
                .filter(t -> !t.getDueDate().toLocalDate().isBefore(start) && !t.getDueDate().toLocalDate().isAfter(end))
                .map(this::taskEvent).forEach(result::add);
        result.sort((a, b) -> a.date().compareTo(b.date()));
        return result;
    }
    private CalendarEventResponse assignmentEvent(Assignment a) {
        return new CalendarEventResponse("ASSIGNMENT", a.getId(), a.getTitle(),
                a.getClassroom().getClassName(), null, a.getDueDate().toLocalDate(),
                a.getTotalMarks() == null ? null : a.getTotalMarks().intValue(), null, null, false);
    }
    private CalendarEventResponse taskEvent(StudyTask t) {
        Assignment a = t.getAssignment();
        Integer duration = t.getEstimatedHours() == null ? null : t.getEstimatedHours().multiply(BigDecimal.valueOf(60)).intValue();
        return new CalendarEventResponse("STUDY_TASK", t.getId(), t.getTitle(), null,
                a == null ? null : a.getTitle(), t.getDueDate().toLocalDate(), null, duration,
                t.getPriority() == null ? "MEDIUM" : t.getPriority().name(), t.getStatus() == StudyTaskStatus.COMPLETED);
    }
}
