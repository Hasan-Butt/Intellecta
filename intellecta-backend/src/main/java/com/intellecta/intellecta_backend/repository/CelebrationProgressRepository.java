package com.intellecta.intellecta_backend.repository;

import com.intellecta.intellecta_backend.model.CelebrationProgress;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface CelebrationProgressRepository extends JpaRepository<CelebrationProgress, Long> {

    /** Locked, so two open tabs cannot both claim the same event. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CelebrationProgress> findByUserId(Long userId);
}
