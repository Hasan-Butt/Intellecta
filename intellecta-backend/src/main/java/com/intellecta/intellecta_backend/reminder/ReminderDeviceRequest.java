package com.intellecta.intellecta_backend.reminder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The browser's push subscription plus what to remind about. p256dh is 65 bytes and auth 16, in URL-safe Base64. */
public record ReminderDeviceRequest(
        @NotBlank @Size(max = ReminderDevice.MAX_ENDPOINT_LENGTH) String endpoint,
        @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{87}") String p256dh,
        @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{22}") String auth,
        @NotBlank @Size(max = 100) String timeZone,
        @NotNull @Valid ReminderSettings settings) {}
