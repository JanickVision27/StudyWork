package com.studywork.repository;

import com.studywork.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Notification persistence — scoped queries for the bell dropdown. */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /** Newest first for the authenticated user's bell. */
    List<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId);

    long countByUserIdAndReadFalse(UUID userId);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    List<Notification> findByUserIdAndReadFalse(UUID userId);
}
