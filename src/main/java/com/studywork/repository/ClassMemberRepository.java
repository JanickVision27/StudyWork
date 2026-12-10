package com.studywork.repository;

import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClassMemberRepository extends JpaRepository<ClassMember, UUID> {

    Optional<ClassMember> findByClassroomAndStudent(Classroom classroom, User student);

    List<ClassMember> findByStudentId(UUID studentId);

    List<ClassMember> findByClassroomId(UUID classroomId);

    boolean existsByClassroomAndStudent(Classroom classroom, User student);

    long countByClassroom(Classroom classroom);
}
