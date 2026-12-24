package com.intellecta.intellecta_backend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * A Google Classroom problem the student can act on. Never uses 401 or 403: the
 * frontend treats those as "logged out of Intellecta" and redirects to the login page.
 */
@Getter
public class ClassroomException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    private ClassroomException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ClassroomException notConfigured() {
        return new ClassroomException(HttpStatus.SERVICE_UNAVAILABLE, "CLASSROOM_NOT_CONFIGURED",
            "Google Classroom is not set up on this server yet.");
    }

    public static ClassroomException notConnected() {
        return new ClassroomException(HttpStatus.CONFLICT, "CLASSROOM_NOT_CONNECTED",
            "Connect Google Classroom first.");
    }

    public static ClassroomException needsReconnect() {
        return new ClassroomException(HttpStatus.CONFLICT, "CLASSROOM_NEEDS_RECONNECT",
            "Google Classroom access has expired or was removed. Please reconnect.");
    }

    public static ClassroomException connectFailed(String message) {
        return new ClassroomException(HttpStatus.BAD_REQUEST, "CLASSROOM_CONNECT_FAILED", message);
    }

    public static ClassroomException googleUnavailable() {
        return new ClassroomException(HttpStatus.BAD_GATEWAY, "CLASSROOM_UNAVAILABLE",
            "Google Classroom could not be reached. Please try again in a few minutes.");
    }

    public static ClassroomException googleRefused() {
        return new ClassroomException(HttpStatus.BAD_GATEWAY, "CLASSROOM_REFUSED",
            "Google refused to share your Classroom data. Your school may have turned off access for other apps.");
    }
}
