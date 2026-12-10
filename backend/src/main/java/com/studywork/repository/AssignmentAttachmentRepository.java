package com.studywork.repository;

import com.studywork.entity.AssignmentAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssignmentAttachmentRepository extends JpaRepository<AssignmentAttachment, UUID> {

    List<AssignmentAttachment> findByAssignmentId(UUID assignmentId);

    void deleteByAssignmentId(UUID assignmentId);
}
