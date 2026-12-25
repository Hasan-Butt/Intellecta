package com.intellecta.intellecta_backend.model;

import com.intellecta.intellecta_backend.util.TimeZones;
import java.time.Duration;
import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.*;
import lombok.*;


@Entity
@Table(name = "study_sessions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StudySession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String subject;

    /** UTC. */
    @Column(name = "started_at")
    private LocalDateTime startTime;

    /** UTC. */
    @Column(name = "ended_at")
    private LocalDateTime endTime;

    /**
     * Older sessions only have these. They hold the time on the student's own clock, without its
     * zone. Nothing writes them any more; docs/time-zone-migration.md describes how to move them.
     */
    @Column(name = "start_time")
    private LocalDateTime legacyStartTime;

    @Column(name = "end_time")
    private LocalDateTime legacyEndTime;

    public LocalDateTime getStartTime() {
        return startTime != null ? startTime : legacyToUtc(legacyStartTime);
    }

    public LocalDateTime getEndTime() {
        return endTime != null ? endTime : legacyToUtc(legacyEndTime);
    }

    private LocalDateTime legacyToUtc(LocalDateTime local) {
        return local == null ? null : TimeZones.toUtc(local, TimeZones.orUtc(user.getTimeZone()));
    }

    @Column(nullable = false)
    @ColumnDefault ("0")
    @Builder.Default
    private int pomodorosCompleted = 0;

    @Column(nullable = false)
    @ColumnDefault("false")
    @Builder.Default
    private boolean deepWork = false;

    // ── Derived helper (not persisted) ────────────────────────────────────────
    @Transient
    public long getDurationMinutes() {
        LocalDateTime start = getStartTime();
        LocalDateTime end = getEndTime();
        if (start == null || end == null) return 0;
        return Duration.between(start, end).toMinutes();
    }
}
