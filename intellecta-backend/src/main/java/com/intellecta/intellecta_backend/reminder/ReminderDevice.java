package com.intellecta.intellecta_backend.reminder;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

/** A browser that gets one reminder a day. The row exists only while reminders are turned on there. */
@Entity
@Table(name = "reminder_devices")
@Getter @Setter @NoArgsConstructor
public class ReminderDevice {

    static final int MAX_ENDPOINT_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Address at the browser maker's push service. Whoever knows it can only send what the keys below encrypt. */
    @Column(nullable = false, unique = true, length = MAX_ENDPOINT_LENGTH)
    private String endpoint;

    @Column(nullable = false)
    private String p256dh;

    @Column(nullable = false)
    private String auth;

    @Column(nullable = false)
    private boolean studyBlocks;

    @Column(nullable = false)
    private boolean reviews;

    @Column(nullable = false)
    private boolean exams;

    @Column(nullable = false)
    private LocalTime remindAt;

    @Column(nullable = false)
    private String timeZone;

    /** In the device's time zone. */
    private LocalDate lastSentOn;
}
