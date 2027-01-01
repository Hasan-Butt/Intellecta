package com.intellecta.intellecta_backend.repository;

import com.intellecta.intellecta_backend.dto.response.PracticeQuizSummary;
import com.intellecta.intellecta_backend.model.PracticeQuiz;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PracticeQuizRepository extends JpaRepository<PracticeQuiz, Long> {

    @Query("SELECT new com.intellecta.intellecta_backend.dto.response.PracticeQuizSummary(q.id, q.title, SIZE(q.questions), q.createdAt) "
        + "FROM PracticeQuiz q WHERE q.user.id = :userId ORDER BY q.createdAt DESC, q.id DESC")
    List<PracticeQuizSummary> findSummaries(Long userId);

    Optional<PracticeQuiz> findByIdAndUserId(Long id, Long userId);
}
