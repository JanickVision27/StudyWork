package com.studywork.repository;

import com.studywork.entity.Assignment;
import com.studywork.enums.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

    List<Assignment> findByClassroomId(UUID classroomId);

    List<Assignment> findByTeacherId(UUID teacherId);

    long countByStatusAndClassroomId(AssignmentStatus status, UUID classroomId);
}
