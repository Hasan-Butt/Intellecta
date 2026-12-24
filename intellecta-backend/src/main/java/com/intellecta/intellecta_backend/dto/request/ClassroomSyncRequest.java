package com.intellecta.intellecta_backend.dto.request;

/** timeZone is the browser's zone, such as "Asia/Karachi". Google sends due times in UTC. */
public record ClassroomSyncRequest(String timeZone) {
}
