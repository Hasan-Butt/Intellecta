package com.intellecta.intellecta_backend.ai;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/** How many AI requests a user made on one day. */
@Entity
@Table(name = "ai_usage", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "used_on"}))
@Getter @NoArgsConstructor
public class AiUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "used_on", nullable = false)
    private LocalDate usedOn;

    @Column(nullable = false)
    private int requests;

    AiUsage(Long userId, LocalDate usedOn) {
        this.userId = userId;
        this.usedOn = usedOn;
    }
}
