package com.studywork.repository;

import com.studywork.entity.StudyTask;
import com.studywork.enums.StudyTaskStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudyTaskRepository
        extends JpaRepository<StudyTask, UUID>, JpaSpecificationExecutor<StudyTask> {

    // Serialize preference/date edits with the scheduler's atomic claim.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StudyTask> findByIdAndStudentId(UUID id, UUID studentId);

    List<StudyTask> findByStudentId(UUID studentId);

    List<StudyTask> findByAssignmentId(UUID assignmentId);

    List<StudyTask> findByStudentIdAndStatus(UUID studentId, StudyTaskStatus status);

    List<StudyTask> findByStudentIdAndStatusIn(UUID studentId,
                                               java.util.Collection<StudyTaskStatus> statuses);

    List<StudyTask> findByStudentIdAndAssignmentId(UUID studentId, UUID assignmentId);

    List<StudyTask> findByStudentIdAndDueDateBetween(UUID studentId, LocalDateTime start, LocalDateTime end);

    /** Status counts for the dashboard (single grouped query). */
    @Query("select t.status, count(t) from StudyTask t where t.student.id = :studentId "
            + "group by t.status")
    List<Object[]> countGroupedByStatus(@Param("studentId") UUID studentId);
}
