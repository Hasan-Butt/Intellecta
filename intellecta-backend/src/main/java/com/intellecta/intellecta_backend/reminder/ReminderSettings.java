package com.intellecta.intellecta_backend.reminder;

import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record ReminderSettings(boolean studyBlocks, boolean reviews, boolean exams, @NotNull LocalTime remindAt) {}
