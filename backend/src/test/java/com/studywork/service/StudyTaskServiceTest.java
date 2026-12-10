package com.studywork.service;

import com.studywork.dto.request.CreateStudyTaskRequest;
import com.studywork.dto.request.UpdateStudyTaskRequest;
import com.studywork.dto.request.UpdateStudyTaskStatusRequest;
import com.studywork.dto.response.StudyTaskResponse;
import com.studywork.entity.Assignment;
import com.studywork.entity.Classroom;
import com.studywork.entity.StudyTask;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.Role;
import com.studywork.enums.StudyTaskPriority;
import com.studywork.enums.StudyTaskStatus;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.StudyTaskRepository;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link StudyTaskService} business logic.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StudyTaskServiceTest {

    @Mock
    private StudyTaskRepository studyTaskRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private ClassMemberRepository classMemberRepository;
    @Mock
    private UserRepository userRepository;

    private StudyTaskService service;

    private User studentA;
    private User studentB;
    private Assignment assignment;
    private Classroom room;

    @BeforeEach
    void setUp() {
        service = new StudyTaskService(studyTaskRepository, assignmentRepository,
                classMemberRepository, userRepository);

        studentA = user("a@study.test", Role.STUDENT);
        studentB = user("b@study.test", Role.STUDENT);

        room = new Classroom();
        room.setId(UUID.randomUUID());
        room.setClassName("Room");
        room.setJoinCode("AAAAAAA");
        room.setActive(true);

        assignment = new Assignment();
        assignment.setId(UUID.randomUUID());
        assignment.setClassroom(room);
        assignment.setTitle("Essay");
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        assignment.setTotalMarks(new BigDecimal("50"));
        assignment.setDueDate(LocalDateTime.now().plusDays(3));
        when(assignmentRepository.findById(assignment.getId()))
                .thenReturn(Optional.of(assignment));

        when(studyTaskRepository.save(any())).thenAnswer(inv -> {
            StudyTask t = inv.getArgument(0);
            if (t.getId() == null) {
                t.setId(UUID.randomUUID());
            }
            return t;
        });
    }

    private User user(String email, Role role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setEmail(email);
        u.setFullName(email);
        u.setRole(role);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private StudyTask ownTask(User owner) {
        StudyTask t = new StudyTask();
        t.setId(UUID.randomUUID());
        t.setStudent(owner);
        t.setTitle("My task");
        t.setStatus(StudyTaskStatus.TODO);
        t.setPriority(StudyTaskPriority.MEDIUM);
        t.setEstimatedHours(new BigDecimal("2"));
        when(studyTaskRepository.findById(t.getId())).thenReturn(Optional.of(t));
        return t;
    }

    private CreateStudyTaskRequest createRequest(String title, String hours) {
        CreateStudyTaskRequest r = new CreateStudyTaskRequest();
        r.setTitle(title);
        r.setEstimatedHours(hours == null ? null : new BigDecimal(hours));
        return r;
    }

    // ------------------------------------------------------------------

    @Test
    void studentCreatesTaskWithDefaults() {
        StudyTaskResponse response = service.createTask(
                "a@study.test", createRequest("Revise ch. 3", "2"));

        ArgumentCaptor<StudyTask> captor = ArgumentCaptor.forClass(StudyTask.class);
        verify(studyTaskRepository).save(captor.capture());
        StudyTask saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(StudyTaskStatus.TODO);
        assertThat(saved.getPriority()).isEqualTo(StudyTaskPriority.MEDIUM); // default
        assertThat(saved.getStudent().getId()).isEqualTo(studentA.getId());
        assertThat(response.getId()).isNotNull();
    }

    @Test
    void nonPositiveHoursAreRejected() {
        assertThatThrownBy(() -> service.createTask(
                "a@study.test", createRequest("x", "0")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("greater than 0");
        assertThatThrownBy(() -> service.createTask(
                "a@study.test", createRequest("x", null)))
                .isInstanceOf(BadRequestException.class);
        verify(studyTaskRepository, never()).save(any());
    }

    @Test
    void studentUpdatesOwnTask() {
        StudyTask task = ownTask(studentA);
        UpdateStudyTaskRequest update = new UpdateStudyTaskRequest();
        update.setTitle("Renamed");
        update.setPriority(StudyTaskPriority.HIGH);

        StudyTaskResponse response = service.updateTask(
                "a@study.test", task.getId(), update);

        assertThat(task.getTitle()).isEqualTo("Renamed");
        assertThat(task.getPriority()).isEqualTo(StudyTaskPriority.HIGH);
        verify(studyTaskRepository).save(task);
        assertThat(response.getTitle()).isEqualTo("Renamed");
    }

    @Test
    void studentCompletesOwnTaskViaValidTransition() {
        StudyTask task = ownTask(studentA);
        UpdateStudyTaskStatusRequest status = new UpdateStudyTaskStatusRequest();
        status.setStatus(StudyTaskStatus.COMPLETED);

        StudyTaskResponse response = service.updateTaskStatus(
                "a@study.test", task.getId(), status);

        assertThat(task.getStatus()).isEqualTo(StudyTaskStatus.COMPLETED);
        assertThat(response.getStatus()).isEqualTo("COMPLETED"); // response DTO status is a String
    }

    @Test
    void invalidStatusTransitionsAreRejected() {
        StudyTask task = ownTask(studentA);
        UpdateStudyTaskStatusRequest self = new UpdateStudyTaskStatusRequest();
        self.setStatus(StudyTaskStatus.TODO); // same as current
        assertThatThrownBy(() -> service.updateTaskStatus(
                "a@study.test", task.getId(), self))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already in status");

        task.setStatus(StudyTaskStatus.COMPLETED);
        UpdateStudyTaskStatusRequest back = new UpdateStudyTaskStatusRequest();
        back.setStatus(StudyTaskStatus.TODO); // COMPLETED → TODO not allowed
        assertThatThrownBy(() -> service.updateTaskStatus(
                "a@study.test", task.getId(), back))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Invalid status transition");
        assertThat(task.getStatus()).isEqualTo(StudyTaskStatus.COMPLETED);
    }

    @Test
    void studentDeletesOwnTask() {
        StudyTask task = ownTask(studentA);
        service.deleteTask("a@study.test", task.getId());
        verify(studyTaskRepository).delete(task);
    }

    @Test
    void studentCannotModifyAnotherStudentsTask() {
        StudyTask foreign = ownTask(studentB);

        assertThatThrownBy(() -> service.getTaskById("a@study.test", foreign.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        UpdateStudyTaskRequest update = new UpdateStudyTaskRequest();
        update.setTitle("hacked");
        assertThatThrownBy(() -> service.updateTask(
                "a@study.test", foreign.getId(), update))
                .isInstanceOf(ResourceNotFoundException.class);
        UpdateStudyTaskStatusRequest status = new UpdateStudyTaskStatusRequest();
        status.setStatus(StudyTaskStatus.COMPLETED);
        assertThatThrownBy(() -> service.updateTaskStatus(
                "a@study.test", foreign.getId(), status))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deleteTask("a@study.test", foreign.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(studyTaskRepository, never()).save(any());
        verify(studyTaskRepository, never()).delete(any(StudyTask.class));
        assertThat(foreign.getTitle()).isEqualTo("My task");
        assertThat(foreign.getStatus()).isEqualTo(StudyTaskStatus.TODO);
    }

    @Test
    void invalidAssignmentReferenceIsRejected() {
        when(assignmentRepository.findById(any())).thenReturn(Optional.empty());
        CreateStudyTaskRequest withUnknown = createRequest("linked", "1");
        withUnknown.setAssignmentId(UUID.randomUUID());

        assertThatThrownBy(() -> service.createTask("a@study.test", withUnknown))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Assignment not found");
        verify(studyTaskRepository, never()).save(any());
    }

    @Test
    void unenrolledStudentCannotLinkAssignment() {
        when(classMemberRepository.existsByClassroomAndStudent(room, studentA))
                .thenReturn(false);
        CreateStudyTaskRequest withAssignment = createRequest("linked", "1");
        withAssignment.setAssignmentId(assignment.getId());

        assertThatThrownBy(() -> service.createTask("a@study.test", withAssignment))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("enrolled");
        verify(studyTaskRepository, never()).save(any());
    }

    @Test
    void assignmentDataIsUnchangedAfterTaskOperations() {
        when(classMemberRepository.existsByClassroomAndStudent(room, studentA))
                .thenReturn(true);
        String originalTitle = assignment.getTitle();
        AssignmentStatus originalStatus = assignment.getStatus();
        BigDecimal originalMarks = assignment.getTotalMarks();
        LocalDateTime originalDue = assignment.getDueDate();

        // create linked → update → complete → delete (all task-side only)
        CreateStudyTaskRequest linked = createRequest("linked", "1");
        linked.setAssignmentId(assignment.getId());
        service.createTask("a@study.test", linked);
        ArgumentCaptor<StudyTask> captor = ArgumentCaptor.forClass(StudyTask.class);
        verify(studyTaskRepository).save(captor.capture());
        StudyTask linkedTask = captor.getValue();
        when(studyTaskRepository.findById(linkedTask.getId()))
                .thenReturn(Optional.of(linkedTask));

        UpdateStudyTaskRequest update = new UpdateStudyTaskRequest();
        update.setTitle("changed");
        service.updateTask("a@study.test", linkedTask.getId(), update);
        UpdateStudyTaskStatusRequest status = new UpdateStudyTaskStatusRequest();
        status.setStatus(StudyTaskStatus.COMPLETED);
        service.updateTaskStatus("a@study.test", linkedTask.getId(), status);
        service.deleteTask("a@study.test", linkedTask.getId());

        assertThat(assignment.getTitle()).isEqualTo(originalTitle);
        assertThat(assignment.getStatus()).isEqualTo(originalStatus);
        assertThat(assignment.getTotalMarks()).isEqualByComparingTo(originalMarks);
        assertThat(assignment.getDueDate()).isEqualTo(originalDue);
        // the task service never writes to the assignment repository
        verify(assignmentRepository, never()).save(any());
    }
}
