package com.intellecta.intellecta_backend.reminder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

public interface ReminderDeviceRepository extends JpaRepository<ReminderDevice, Long> {

    Optional<ReminderDevice> findByEndpoint(String endpoint);

    /** Returns 1 for the first caller of the day and 0 after that, so two servers never remind twice. */
    @Transactional
    @Modifying
    @Query("""
        UPDATE ReminderDevice d SET d.lastSentOn = :day
        WHERE d.id = :id AND (d.lastSentOn IS NULL OR d.lastSentOn < :day)""")
    int claimDay(Long id, LocalDate day);
}
