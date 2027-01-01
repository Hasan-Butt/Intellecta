package com.intellecta.intellecta_backend.model;

import com.intellecta.intellecta_backend.enums.ClassroomConnectionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

/** A student's link to their Google Classroom account. */
@Entity
@Table(name = "classroom_connections")
// Writes changed columns only, so finishing a sync cannot restore a token replaced meanwhile.
@DynamicUpdate
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ClassroomConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    /** AES-GCM encrypted by ClassroomTokenCipher. Never store or log the plain token. */
    @Column(nullable = false, length = 4000)
    private String encryptedRefreshToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ClassroomConnectionStatus status;

    private Instant lastSyncedAt;
}
