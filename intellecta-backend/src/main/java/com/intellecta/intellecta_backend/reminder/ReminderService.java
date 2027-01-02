package com.intellecta.intellecta_backend.reminder;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Optional;

/** Turns reminders on and off for one browser. Knowing its push address proves that the request comes from it. */
@Service
@RequiredArgsConstructor
public class ReminderService {

    private final ReminderDeviceRepository deviceRepository;
    private final PushSender pushSender;

    @Transactional(readOnly = true)
    public Optional<ReminderSettings> find(Long userId, String endpoint) {
        return deviceRepository.findByEndpoint(endpoint)
            .filter(device -> device.getUserId().equals(userId))
            .map(d -> new ReminderSettings(d.isStudyBlocks(), d.isReviews(), d.isExams(), d.getRemindAt()));
    }

    @Transactional
    public void save(Long userId, ReminderDeviceRequest request) {
        if (!pushSender.isConfigured()) throw new IllegalStateException("Reminders are not set up on this server yet.");
        if (!PushSender.isPushService(request.endpoint())) {
            throw new IllegalArgumentException("Reminders do not support this browser yet.");
        }
        ReminderDevice device = deviceRepository.findByEndpoint(request.endpoint()).orElseGet(ReminderDevice::new);
        if (!userId.equals(device.getUserId())) {
            // Someone else used this browser before.
            device.setUserId(userId);
            device.setLastSentOn(null);
        }
        ReminderSettings settings = request.settings();
        device.setEndpoint(request.endpoint());
        device.setP256dh(request.p256dh());
        device.setAuth(request.auth());
        device.setTimeZone(validZone(request.timeZone()));
        device.setStudyBlocks(settings.studyBlocks());
        device.setReviews(settings.reviews());
        device.setExams(settings.exams());
        device.setRemindAt(settings.remindAt());
        deviceRepository.save(device);
    }

    @Transactional
    public void remove(Long userId, String endpoint) {
        deviceRepository.findByEndpoint(endpoint)
            .filter(device -> device.getUserId().equals(userId))
            .ifPresent(deviceRepository::delete);
    }

    private static String validZone(String timeZone) {
        try {
            return ZoneId.of(timeZone).getId();
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + timeZone);
        }
    }
}
