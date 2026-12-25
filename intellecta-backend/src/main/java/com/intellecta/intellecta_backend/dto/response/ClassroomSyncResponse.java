package com.intellecta.intellecta_backend.dto.response;

import java.time.Instant;

public record ClassroomSyncResponse(int coursesAdded, int deadlinesAdded, int deadlinesUpdated,
                                    int coursesWithoutAccess, Instant syncedAt) {
}
