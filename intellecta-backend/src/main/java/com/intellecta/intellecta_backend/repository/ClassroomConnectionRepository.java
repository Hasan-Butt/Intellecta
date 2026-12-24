package com.intellecta.intellecta_backend.repository;

import com.intellecta.intellecta_backend.model.ClassroomConnection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface ClassroomConnectionRepository extends JpaRepository<ClassroomConnection, Long> {

    Optional<ClassroomConnection> findByUserId(Long userId);

    /** Makes two syncs of the same account run one after the other, so neither imports twice. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ClassroomConnection c where c.user.id = :userId")
    Optional<ClassroomConnection> lockByUserId(Long userId);

    /** Does nothing if the student has reconnected since, because the stored token is then a new one. */
    @Transactional
    @Modifying
    @Query("""
        update ClassroomConnection c
        set c.status = com.intellecta.intellecta_backend.enums.ClassroomConnectionStatus.NEEDS_RECONNECT
        where c.user.id = :userId and c.encryptedRefreshToken = :rejectedToken""")
    void markNeedsReconnect(Long userId, String rejectedToken);
}
