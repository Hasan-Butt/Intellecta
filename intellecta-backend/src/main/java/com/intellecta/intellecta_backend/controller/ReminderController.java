package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.reminder.PushSender;
import com.intellecta.intellecta_backend.reminder.ReminderDeviceRequest;
import com.intellecta.intellecta_backend.reminder.ReminderService;
import com.intellecta.intellecta_backend.reminder.ReminderSettings;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Push addresses are secret, so they travel in request bodies and never in a URL. */
@RestController
@RequestMapping("/api/reminders")
@RequiredArgsConstructor
public class ReminderController {

    private final ReminderService reminderService;
    private final PushSender pushSender;

    /** publicKey is null while reminders are not set up on this server. */
    public record StatusResponse(String publicKey) {}

    public record EndpointRequest(@NotBlank String endpoint) {}

    @GetMapping
    public StatusResponse status() {
        return new StatusResponse(pushSender.getPublicKey());
    }

    /** This device's settings, or 204 when reminders are off here. */
    @PostMapping("/device/find")
    public ResponseEntity<ReminderSettings> find(@Valid @RequestBody EndpointRequest request) {
        return reminderService.find(currentUserId(), request.endpoint()).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/device")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(@Valid @RequestBody ReminderDeviceRequest request) {
        reminderService.save(currentUserId(), request);
    }

    @PostMapping("/device/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@Valid @RequestBody EndpointRequest request) {
        reminderService.remove(currentUserId(), request.endpoint());
    }

    private static Long currentUserId() {
        return SecurityUtils.getAuthenticatedUser().getId();
    }
}
