package com.studywork.repository;

import com.studywork.entity.SubmissionAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SubmissionAttemptRepository extends JpaRepository<SubmissionAttempt, UUID> {

    List<SubmissionAttempt> findBySubmissionIdOrderByAttemptNumberDesc(UUID submissionId);
}
