package com.intellecta.intellecta_backend.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {

    Optional<AiUsage> findByUserIdAndUsedOn(Long userId, LocalDate usedOn);

    /** Checks and counts in one statement, so parallel requests cannot pass the limit. */
    @Modifying
    @Transactional
    @Query("UPDATE AiUsage u SET u.requests = u.requests + 1 WHERE u.userId = :userId AND u.usedOn = :day AND u.requests < :limit")
    int countRequest(Long userId, LocalDate day, int limit);

    @Modifying
    @Transactional
    @Query("UPDATE AiUsage u SET u.requests = u.requests - 1 WHERE u.userId = :userId AND u.usedOn = :day AND u.requests > 0")
    int giveBackRequest(Long userId, LocalDate day);
}
