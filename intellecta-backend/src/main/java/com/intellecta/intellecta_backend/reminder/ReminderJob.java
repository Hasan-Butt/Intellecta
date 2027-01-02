package com.intellecta.intellecta_backend.reminder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.*;

/** Sends each device its daily reminder at the time the student chose. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReminderJob {

    /** After a server outage a reminder may be this late. Later than that it is skipped. */
    private static final Duration MAX_DELAY = Duration.ofHours(1);

    private final ReminderDeviceRepository deviceRepository;
    private final ReminderWriter reminderWriter;
    private final PushSender pushSender;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void sendDueReminders() {
        if (pushSender.isConfigured()) sendDueReminders(clock.instant());
    }

    void sendDueReminders(Instant now) {
        for (ReminderDevice device : deviceRepository.findAll()) {
            try {
                ZonedDateTime local = now.atZone(ZoneId.of(device.getTimeZone()));
                if (isDue(device, local) && deviceRepository.claimDay(device.getId(), local.toLocalDate()) == 1) {
                    remind(device, local.toLocalDate());
                }
            } catch (RuntimeException e) {
                // One broken device must not stop the reminders of everyone after it.
                log.error("Could not remind device {}", device.getId(), e);
            }
        }
    }

    private static boolean isDue(ReminderDevice device, ZonedDateTime local) {
        if (device.getLastSentOn() != null && !device.getLastSentOn().isBefore(local.toLocalDate())) return false;
        Duration late = Duration.between(device.getRemindAt(), local.toLocalTime());
        return !late.isNegative() && late.compareTo(MAX_DELAY) < 0;
    }

    private void remind(ReminderDevice device, LocalDate today) {
        reminderWriter.write(device, today).ifPresent(reminder -> {
            PushSender.Result result = pushSender.send(device, jsonMapper.writeValueAsString(reminder));
            if (result == PushSender.Result.DEVICE_GONE) deviceRepository.deleteById(device.getId());
        });
    }
}
