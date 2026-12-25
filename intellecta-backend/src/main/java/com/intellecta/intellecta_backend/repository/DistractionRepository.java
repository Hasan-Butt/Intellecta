package com.intellecta.intellecta_backend.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.intellecta.intellecta_backend.model.DistractionEntry;

public interface DistractionRepository extends JpaRepository<DistractionEntry, Long> {

    // Most recent entry
    DistractionEntry findTopByUserIdOrderByLoggedAtDesc(Long userId);

    // All entries for a user
    List<DistractionEntry> findByUserIdOrderByLoggedAtDesc(Long userId);

    List<DistractionEntry> findByUserIdAndLoggedAtGreaterThanEqual(Long userId, LocalDateTime fromUtc);
}
