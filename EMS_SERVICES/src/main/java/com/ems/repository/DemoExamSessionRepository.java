package com.ems.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.ems.entity.DemoExamSession;
import com.ems.entity.User;
import com.ems.enums.CertificationLevel;
import com.ems.enums.DemoExamStatus;

public interface DemoExamSessionRepository extends JpaRepository<DemoExamSession, Long> {

    /** Ownership is part of the lookup: another candidate's token reads as not found. */
    Optional<DemoExamSession> findBySessionTokenAndUserEmailIgnoreCase(UUID sessionToken, String email);

    Optional<DemoExamSession> findFirstByUserAndCertificationLevelAndStatusOrderByStartedAtDesc(
            User user, CertificationLevel certificationLevel, DemoExamStatus status);

    long countByUserAndCertificationLevelAndStartedAtGreaterThanEqual(
            User user, CertificationLevel certificationLevel, Instant since);

    List<DemoExamSession> findByUserOrderByStartedAtDesc(User user, Pageable pageable);
}
