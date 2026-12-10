package com.studywork.repository;

import com.studywork.entity.Assignment;
import com.studywork.enums.AssignmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

    List<Assignment> findByClassroomId(UUID classroomId);

    List<Assignment> findByTeacherId(UUID teacherId);

    long countByStatusAndClassroomId(AssignmentStatus status, UUID classroomId);

    Page<Assignment> findByTeacherId(UUID teacherId, Pageable pageable);

    Page<Assignment> findByClassroomId(UUID classroomId, Pageable pageable);

    Page<Assignment> findByClassroomIdInAndStatus(List<UUID> classroomIds,
                                                  AssignmentStatus status,
                                                  Pageable pageable);

    Page<Assignment> findByClassroomIdAndStatusNot(UUID classroomId,
                                                   AssignmentStatus status,
                                                   Pageable pageable);

    List<Assignment> findByClassroomIdInAndStatus(List<UUID> classroomIds,
                                                  AssignmentStatus status);
}
