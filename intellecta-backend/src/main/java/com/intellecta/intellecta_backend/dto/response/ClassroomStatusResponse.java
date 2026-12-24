package com.intellecta.intellecta_backend.dto.response;

import com.intellecta.intellecta_backend.enums.ClassroomConnectionStatus;

import java.time.Instant;

public record ClassroomStatusResponse(boolean configured, ClassroomConnectionStatus status, Instant lastSyncedAt) {
}
