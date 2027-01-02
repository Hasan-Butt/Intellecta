package com.intellecta.intellecta_backend.repository;

import com.intellecta.intellecta_backend.model.StudyPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudyPlanRepository extends JpaRepository<StudyPlan, Long> {

    Optional<StudyPlan> findByUserId(Long userId);
}
