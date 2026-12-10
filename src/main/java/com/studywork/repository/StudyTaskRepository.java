package com.studywork.repository;

import com.studywork.entity.StudyTask;
import com.studywork.enums.StudyTaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface StudyTaskRepository extends JpaRepository<StudyTask, UUID> {

    List<StudyTask> findByStudentId(UUID studentId);

    List<StudyTask> findByAssignmentId(UUID assignmentId);

    List<StudyTask> findByStudentIdAndStatus(UUID studentId, StudyTaskStatus status);

    List<StudyTask> findByStudentIdAndDueDateBetween(UUID studentId, LocalDateTime start, LocalDateTime end);
}
