package com.intellecta.intellecta_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * How much of a user's progress the app has already celebrated. Kept apart from {@link User} so
 * that saving one never overwrites the other.
 */
@Entity
@Table(name = "celebration_progress")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class CelebrationProgress {

    @Id
    private Long userId;

    @Column(nullable = false)
    private long xp;

    /** The study day whose streak was celebrated last. */
    private LocalDate streakDate;
}
