package com.intellecta.intellecta_backend.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ProfileUpdateDto(
    @Size(max = 50) String username,
    @Size(max = 1000) String bio,
    String avatarUrl,
    Boolean studyReminders,
    Boolean achievementAlerts,
    Boolean weeklyReports,
    Boolean anonymousMode,
    @Pattern(regexp = "light|dark|playful", message = "Unknown theme") String theme,
    @Pattern(regexp = "on|mini|off", message = "Unknown mascot setting") String mascot,
    @Size(max = 50) String timeZone
) {}
