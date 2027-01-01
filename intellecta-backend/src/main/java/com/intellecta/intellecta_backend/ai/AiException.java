package com.intellecta.intellecta_backend.ai;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * An AI problem to show to the student. Never uses 401 or 403: the frontend treats those
 * as "logged out of Intellecta" and redirects to the login page.
 */
@Getter
public class AiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    private AiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static AiException notConfigured() {
        return new AiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED",
            "AI features are not set up on this server yet.");
    }

    public static AiException limitReached(int dailyLimit) {
        return new AiException(HttpStatus.TOO_MANY_REQUESTS, "AI_LIMIT_REACHED",
            "You have used all " + dailyLimit + " AI requests for today. Please come back tomorrow.");
    }

    public static AiException unavailable() {
        return new AiException(HttpStatus.BAD_GATEWAY, "AI_UNAVAILABLE",
            "The AI service could not be reached. Please try again in a few minutes.");
    }

    public static AiException noAnswer() {
        return new AiException(HttpStatus.UNPROCESSABLE_ENTITY, "AI_NO_ANSWER",
            "The AI could not work with this material. Please try different material.");
    }
}
