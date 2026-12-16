package com.studywork.repository;

import com.studywork.entity.ClassMember;
import com.studywork.entity.Classroom;
import com.studywork.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClassMemberRepository extends JpaRepository<ClassMember, UUID> {

    Optional<ClassMember> findByClassroomAndStudent(Classroom classroom, User student);

    List<ClassMember> findByStudentId(UUID studentId);

    List<ClassMember> findByClassroomId(UUID classroomId);

    List<ClassMember> findByStatus(com.studywork.enums.ClassMemberStatus status);

    boolean existsByClassroomAndStudentAndStatus(Classroom classroom, User student,
                                               com.studywork.enums.ClassMemberStatus status);

    boolean existsByClassroomAndStudent(Classroom classroom, User student);

    long countByClassroom(Classroom classroom);

    /** One grouped query for dashboard member counts (no N+1). */
    @Query("select m.classroom.id, count(m) from ClassMember m "
            + "where m.status = :status and m.classroom.id in :ids "
            + "group by m.classroom.id")
    List<Object[]> countByClassroomIdsAndStatus(
            @Param("status") com.studywork.enums.ClassMemberStatus status,
            @Param("ids") Collection<UUID> ids);
}
