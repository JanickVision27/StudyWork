package com.studywork.repository;

import com.studywork.entity.User;
import com.studywork.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    /** Find administrator recipients for first-time registration alerts. */
    List<User> findAllByRole(Role role);

    /** Serialize two administrators reviewing the same registration. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForReview(@Param("id") UUID id);

    boolean existsByEmail(String email);
}
