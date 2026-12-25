package com.intellecta.intellecta_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A quiz a student made for themselves. Only they can see it, and it earns no XP. */
@Entity
@Table(name = "practice_quizzes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PracticeQuiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false)
    private Instant createdAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "practice_quiz_id", nullable = false)
    @OrderColumn(name = "position")
    @Builder.Default
    private List<PracticeQuestion> questions = new ArrayList<>();
}
