package com.studywork.repository;

import com.studywork.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Notification persistence — scoped queries for the bell dropdown. */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    // Apply the same audience rule to list, counts and both read operations.
    String VISIBLE = " from Notification n where n.user.id = ?1 and (n.type is null or "
            + "n.type not in ('STUDY_REMINDER', 'STUDY_TASK_REMINDER') or "
            + "n.user.role = com.studywork.enums.Role.STUDENT)";

    /** Newest first for the authenticated user's bell. */
    @Query("select n" + VISIBLE + " order by n.createdAt desc")
    List<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @Query("select count(n)" + VISIBLE + " and n.read = false")
    long countByUserIdAndReadFalse(UUID userId);

    @Query("select n" + VISIBLE + " and n.id = ?2")
    Optional<Notification> findByUserIdAndId(UUID userId, UUID id);

    @Query("select n" + VISIBLE + " and n.read = false")
    List<Notification> findByUserIdAndReadFalse(UUID userId);
}
