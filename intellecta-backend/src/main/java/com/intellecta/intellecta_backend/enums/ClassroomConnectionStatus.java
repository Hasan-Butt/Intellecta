package com.intellecta.intellecta_backend.enums;

public enum ClassroomConnectionStatus {
    NOT_CONNECTED,
    CONNECTED,
    /** Google no longer accepts the stored token, for example because access was revoked. */
    NEEDS_RECONNECT
}
