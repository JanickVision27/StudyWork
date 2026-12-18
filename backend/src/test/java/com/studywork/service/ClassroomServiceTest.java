package com.studywork.service;

import com.studywork.dto.request.CreateClassroomRequest;
import com.studywork.dto.request.JoinClassroomRequest;
import com.studywork.dto.request.UpdateClassroomRequest;
import com.studywork.dto.response.ClassroomResponse;
import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.User;
import com.studywork.enums.AccountStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.BusinessRuleException;
import com.studywork.exception.DuplicateResourceException;
import com.studywork.exception.ForbiddenException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.ClassroomRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * STEP 21 — unit tests for {@link ClassroomService} business logic.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClassroomServiceTest {

    @Mock
    private ClassroomRepository classroomRepository;
    @Mock
    private ClassMemberRepository classMemberRepository;
    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private UserRepository userRepository;

    private ClassroomService service;

    private User teacherA;
    private User teacherB;
    private User student;

    @BeforeEach
    void setUp() {
        service = new ClassroomService(classroomRepository, classMemberRepository,
                assignmentRepository, submissionRepository, userRepository);

        teacherA = user("a@study.test", Role.TEACHER);
        teacherB = user("b@study.test", Role.TEACHER);
        student = user("s@study.test", Role.STUDENT);

        when(classroomRepository.save(any())).thenAnswer(inv -> {
            Classroom c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(UUID.randomUUID());
            }
            return c;
        });
        when(classMemberRepository.save(any())).thenAnswer(inv -> {
            ClassMember m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId(UUID.randomUUID());
            }
            return m;
        });
        when(classMemberRepository.countByClassroom(any())).thenReturn(0L);
    }

    private User user(String email, Role role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setEmail(email);
        u.setFullName(email);
        u.setRole(role);
        u.setAccountStatus(AccountStatus.APPROVED);
        u.setEmailVerified(true);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private CreateClassroomRequest createRequest(String name) {
        CreateClassroomRequest r = new CreateClassroomRequest();
        r.setClassName(name);
        r.setSubject("  Mathematics  ");
        return r;
    }

    private Classroom ownedClassroom(User owner) {
        Classroom c = new Classroom();
        c.setId(UUID.randomUUID());
        c.setTeacher(owner);
        c.setClassName("Room of " + owner.getEmail());
        c.setJoinCode("ABCDEFG");
        c.setActive(true);
        when(classroomRepository.findById(c.getId())).thenReturn(Optional.of(c));
        return c;
    }

    // ------------------------------------------------------------------

    @Test
    void teacherCreatesClassroomWithFullSubjectPrefixAndRandomSuffix() {
        ClassroomResponse response = service.createClassroom(
                "a@study.test", createRequest("Algebra"));

        ArgumentCaptor<Classroom> captor = ArgumentCaptor.forClass(Classroom.class);
        verify(classroomRepository).save(captor.capture());
        Classroom saved = captor.getValue();
        assertThat(saved.getClassName()).isEqualTo("Algebra");
        assertThat(response.getSubject()).isEqualTo("Mathematics");
        assertThat(saved.getTeacher().getId()).isEqualTo(teacherA.getId());
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getJoinCode()).matches("MATHEMATICS-[A-HJ-KM-NP-Z2-9]{6}");
        assertThat(response.getJoinCode()).isEqualTo(saved.getJoinCode());
    }

    @Test
    void subjectIsRequiredForNewClassroom() {
        CreateClassroomRequest request = createRequest("Algebra");
        request.setSubject("  ");

        assertThatThrownBy(() -> service.createClassroom("a@study.test", request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Subject");
        verify(classroomRepository, never()).save(any());
    }

    @Test
    void longAndPunctuatedSubjectsAreSafelyNormalized() {
        assertThat(ClassroomService.joinCodePrefix("Computer Science")).isEqualTo("COMPUTERSCIENCE");
        assertThat(ClassroomService.joinCodePrefix("Crème brûlée")).isEqualTo("CREMEBRULEE");
        assertThat(ClassroomService.joinCodePrefix("!!!")).isEqualTo("CLASS");
        String longPrefix = ClassroomService.joinCodePrefix(
                "Advanced Quantum Computing And Computational Mathematics");
        assertThat(longPrefix).hasSize(24);
        assertThat(longPrefix + "-7K2P9X").hasSize(31);
    }

    @Test
    void generationRetriesWhenRandomCandidateAlreadyExists() {
        when(classroomRepository.existsByJoinCode(anyString())).thenReturn(true, false);

        ClassroomResponse response = service.createClassroom(
                "a@study.test", createRequest("Algebra"));

        assertThat(response.getJoinCode()).startsWith("MATHEMATICS-");
        verify(classroomRepository, times(2)).existsByJoinCode(anyString());
    }

    @Test
    void joinCodesAreUniqueAcrossClassrooms() {
        ClassroomResponse first = service.createClassroom(
                "a@study.test", createRequest("One"));
        ClassroomResponse second = service.createClassroom(
                "b@study.test", createRequest("Two"));
        assertThat(first.getJoinCode()).isNotEqualTo(second.getJoinCode());
    }

    @Test
    void studentJoinsClassroomWithValidCode() {
        Classroom room = ownedClassroom(teacherA);
        when(classroomRepository.findByJoinCode("ABCDEFG")).thenReturn(Optional.of(room));
        when(classMemberRepository.existsByClassroomAndStudent(room, student))
                .thenReturn(false);

        JoinClassroomRequest join = new JoinClassroomRequest();
        join.setJoinCode("abcdefg"); // lowercase input is normalized
        ClassroomResponse response = service.joinClassroom("s@study.test", join);

        ArgumentCaptor<ClassMember> captor = ArgumentCaptor.forClass(ClassMember.class);
        verify(classMemberRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(ClassMemberStatus.ACTIVE);
        assertThat(captor.getValue().getStudent().getId()).isEqualTo(student.getId());
        assertThat(response.getId()).isEqualTo(room.getId());
    }

    @Test
    void studentJoinsWithLowercaseSubjectBasedCode() {
        Classroom room = ownedClassroom(teacherA);
        room.setJoinCode("MATHS-7K2P9X");
        when(classroomRepository.findByJoinCode("MATHS-7K2P9X")).thenReturn(Optional.of(room));
        JoinClassroomRequest join = new JoinClassroomRequest();
        join.setJoinCode("maths-7k2p9x");

        ClassroomResponse response = service.joinClassroom("s@study.test", join);

        assertThat(response.getId()).isEqualTo(room.getId());
        verify(classMemberRepository).save(any(ClassMember.class));
    }

    @Test
    void invalidJoinCodeIsRejected() {
        JoinClassroomRequest join = new JoinClassroomRequest();
        join.setJoinCode("NOPE123");
        when(classroomRepository.findByJoinCode("NOPE123")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.joinClassroom("s@study.test", join))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Invalid join code");
        verify(classMemberRepository, never()).save(any());
    }

    @Test
    void duplicateEnrolmentIsRejected() {
        Classroom room = ownedClassroom(teacherA);
        when(classroomRepository.findByJoinCode("ABCDEFG")).thenReturn(Optional.of(room));
        when(classMemberRepository.existsByClassroomAndStudent(room, student))
                .thenReturn(true);

        JoinClassroomRequest join = new JoinClassroomRequest();
        join.setJoinCode("ABCDEFG");

        assertThatThrownBy(() -> service.joinClassroom("s@study.test", join))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already a member");
        verify(classMemberRepository, never()).save(any());
    }

    @Test
    void inactiveClassroomRejectsJoins() {
        Classroom room = ownedClassroom(teacherA);
        room.setActive(false);
        when(classroomRepository.findByJoinCode("ABCDEFG")).thenReturn(Optional.of(room));

        JoinClassroomRequest join = new JoinClassroomRequest();
        join.setJoinCode("ABCDEFG");

        assertThatThrownBy(() -> service.joinClassroom("s@study.test", join))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void studentCannotManageClassroom() {
        Classroom room = ownedClassroom(teacherA);
        UpdateClassroomRequest update = new UpdateClassroomRequest();
        update.setClassName("Hijacked");

        assertThatThrownBy(() -> service.updateClassroom(
                "s@study.test", room.getId(), update))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.deleteClassroom("s@study.test", room.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getClassroomMembers(
                "s@study.test", room.getId()))
                .isInstanceOf(ForbiddenException.class);
        verify(classroomRepository, never()).save(any());
        verify(classroomRepository, never()).delete(any(Classroom.class));
    }

    @Test
    void editingSubjectDoesNotRegenerateExistingJoinCode() {
        Classroom room = ownedClassroom(teacherA);
        room.setSubject("Mathematics");
        room.setJoinCode("MATHS-7K2P9X");
        UpdateClassroomRequest update = new UpdateClassroomRequest();
        update.setSubject("Physics");

        ClassroomResponse response = service.updateClassroom("a@study.test", room.getId(), update);

        assertThat(response.getSubject()).isEqualTo("Physics");
        assertThat(response.getJoinCode()).isEqualTo("MATHS-7K2P9X");
    }

    @Test
    void administratorCannotListPortalClassrooms() {
        User admin = user("admin@study.test", Role.ADMIN);

        assertThatThrownBy(() -> service.getClassrooms(admin.getEmail()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Administrators");
    }

    @Test
    void teacherCannotManageAnotherTeachersClassroom() {
        Classroom room = ownedClassroom(teacherA);
        UpdateClassroomRequest update = new UpdateClassroomRequest();
        update.setClassName("Stolen");

        assertThatThrownBy(() -> service.updateClassroom(
                "b@study.test", room.getId(), update))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("classroom teacher");
        assertThatThrownBy(() -> service.deleteClassroom("b@study.test", room.getId()))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.getClassroomMembers(
                "b@study.test", room.getId()))
                .isInstanceOf(ForbiddenException.class);
        // owner still succeeds
        UpdateClassroomRequest ownerUpdate = new UpdateClassroomRequest();
        ownerUpdate.setClassName("Renamed");
        ClassroomResponse ok = service.updateClassroom(
                "a@study.test", room.getId(), ownerUpdate);
        assertThat(ok.getClassName()).isEqualTo("Renamed");
    }
}
