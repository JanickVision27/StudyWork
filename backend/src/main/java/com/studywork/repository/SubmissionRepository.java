package com.studywork.repository;

import com.studywork.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubmissionRepository extends JpaRepository<Submission, UUID> {

    Optional<Submission> findByAssignmentIdAndStudentId(UUID assignmentId, UUID studentId);

    List<Submission> findByAssignmentId(UUID assignmentId);

    long countByAssignmentId(UUID assignmentId);

    /**
     * Assignment ids the student has already submitted for (single
     * projection query — avoids hydrating Submission entities, whose inverse
     * one-to-one {@code feedback} association is resolved per row by
     * Hibernate even when declared LAZY).
     */
    @Query("select s.assignment.id from Submission s "
            + "where s.student.id = :studentId and s.assignment.id in :assignmentIds")
    List<UUID> findSubmittedAssignmentIds(
            @Param("studentId") UUID studentId,
            @Param("assignmentIds") Collection<UUID> assignmentIds);

    /** Status counts per classroom for the teacher dashboard (single query). */
    @Query("select s.assignment.classroom.id, s.status, count(s) from Submission s "
            + "where s.assignment.classroom.id in :classroomIds "
            + "group by s.assignment.classroom.id, s.status")
    List<Object[]> countByClassroomIdsGroupedByStatus(
            @Param("classroomIds") Collection<UUID> classroomIds);

    /** Submissions without any feedback yet (pending grading, single query). */
    @Query("select count(s) from Submission s left join s.feedback f "
            + "where s.assignment.classroom.id in :classroomIds and f.id is null")
    long countWithoutFeedbackByClassroomIds(
            @Param("classroomIds") Collection<UUID> classroomIds);

    /**
     * Recent feedback for a student's submissions — one query returning
     * (assignmentTitle, marksAwarded, comments, createdAt) tuples.
     */
    @Query("select a.title, f.marksAwarded, f.comments, f.createdAt "
            + "from Submission s join s.feedback f join s.assignment a "
            + "where s.student.id = :studentId order by f.createdAt desc")
    List<Object[]> findRecentFeedbackTuples(@Param("studentId") UUID studentId);
}
