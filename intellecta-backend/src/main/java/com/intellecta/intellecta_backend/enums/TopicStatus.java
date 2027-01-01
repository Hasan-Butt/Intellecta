package com.intellecta.intellecta_backend.enums;

public enum TopicStatus {
    NOT_STARTED,
    IN_PROGRESS,
    REVIEWED,
    MASTERED;

    /** Learned topics are worth reviewing again; the others still have to be learned. */
    public boolean isLearned() {
        return this == REVIEWED || this == MASTERED;
    }
}