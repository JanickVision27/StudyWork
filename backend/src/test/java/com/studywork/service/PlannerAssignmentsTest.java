package com.studywork.service;

import com.studywork.entity.Assignment;
import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.User;
import com.studywork.enums.AssignmentStatus;
import com.studywork.enums.ClassMemberStatus;
import com.studywork.enums.Role;
import com.studywork.repository.AssignmentRepository;
import com.studywork.repository.ClassMemberRepository;
import com.studywork.repository.SubmissionRepository;
import com.studywork.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PlannerAssignmentsTest {
    @Test
    void excludesOnlyTheCurrentStudentsSubmittedWork() {
        var users = mock(UserRepository.class);
        var assignments = mock(AssignmentRepository.class);
        var memberships = mock(ClassMemberRepository.class);
        var submissions = mock(SubmissionRepository.class);
        var planner = new PlannerService(null, null, null, users, assignments, memberships,
                null, null, null, submissions);
        var room = new Classroom();
        room.setId(UUID.randomUUID());
        room.setActive(true);
        var member = new ClassMember();
        member.setClassroom(room);
        member.setStatus(ClassMemberStatus.ACTIVE);
        var first = new Assignment();
        first.setId(UUID.randomUUID());
        var second = new Assignment();
        second.setId(UUID.randomUUID());
        when(assignments.findByClassroomIdInAndStatus(List.of(room.getId()), AssignmentStatus.PUBLISHED))
                .thenReturn(List.of(first, second));
        for (var submitted : List.of(first, second)) {
            var student = new User();
            student.setId(UUID.randomUUID());
            student.setRole(Role.STUDENT);
            String email = student.getId() + "@example.test";
            when(users.findByEmail(email)).thenReturn(Optional.of(student));
            when(memberships.findByStudentId(student.getId())).thenReturn(List.of(member));
            when(submissions.findSubmittedAssignmentIds(student.getId(), List.of(first.getId(), second.getId())))
                    .thenReturn(List.of(submitted.getId()));
            assertThat(planner.assignmentsFor(email)).extracting(row -> row.id())
                    .containsExactly(submitted == first ? second.getId() : first.getId());
        }
    }
}
