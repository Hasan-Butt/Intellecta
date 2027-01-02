package com.intellecta.intellecta_backend.config;

import lombok.extern.slf4j.Slf4j;
import com.intellecta.intellecta_backend.ai.AiException;
import com.intellecta.intellecta_backend.exception.ClassroomException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResourceFound(NoResourceFoundException e) {
        return ResponseEntity.status(404).body(Map.of(
            "error", "Not Found", 
            "message", "The requested endpoint does not exist."
        ));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError fe : e.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fe.getField(), fe.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(Map.of("error", "Validation failed", "fields", fieldErrors));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException e) {
        return ResponseEntity.status(401).body(Map.of("error", "Unauthorized", "message", e.getMessage()));
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, String>> handleUnreadableInput(Exception e) {
        return ResponseEntity.badRequest().body(Map.of(
            "error", "Bad Request",
            "message", "The request contains a value in the wrong format."
        ));
    }

    @ExceptionHandler(DateTimeParseException.class)
    public ResponseEntity<Map<String, String>> handleBadDate(DateTimeParseException e) {
        return ResponseEntity.badRequest().body(Map.of(
            "error", "Bad Request",
            "message", "\"" + e.getParsedString() + "\" is not a valid date. Use YYYY-MM-DD."
        ));
    }

    @ExceptionHandler(ClassroomException.class)
    public ResponseEntity<Map<String, String>> handleClassroom(ClassroomException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getCode(), "message", e.getMessage()));
    }

    @ExceptionHandler(AiException.class)
    public ResponseEntity<Map<String, String>> handleAi(AiException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getCode(), "message", e.getMessage()));
    }

    // Intentional "bad request" exceptions thrown by service/controller code
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "Bad Request", "message", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleIllegalState(IllegalStateException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "Bad Request", "message", e.getMessage()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>> handleFailedLogin(AuthenticationException e) {
        return ResponseEntity.status(401).body(Map.of("error", "Unauthorized", "message", e.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException e) {
        String name = nameOf(e.getStatusCode());
        return ResponseEntity.status(e.getStatusCode()).body(Map.of(
            "error", name, "message", e.getReason() != null ? e.getReason() : name));
    }

    // Intentional RuntimeExceptions thrown with a message (e.g. "User not found") are still caught here,
    // but now as 500 so they don't mask real bugs as client errors. Their message is written for users.
    // Any other class comes from a library or a bug, and its message can hold SQL or class names.
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntime(RuntimeException e) {
        log.error("Request failed", e);
        boolean intentional = e.getClass() == RuntimeException.class && e.getCause() == null && e.getMessage() != null;
        return ResponseEntity.status(500).body(Map.of(
            "error", "Internal Server Error",
            "message", intentional ? e.getMessage() : "An unexpected error occurred"
        ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleGeneric(Exception e) {
        // Spring's own refusals, such as a wrong HTTP method or a missing parameter, know their status.
        if (e instanceof ErrorResponse refusal && refusal.getStatusCode().is4xxClientError()) {
            return ResponseEntity.status(refusal.getStatusCode()).headers(refusal.getHeaders())
                .body(Map.of("error", nameOf(refusal.getStatusCode()), "message", "The request is not valid for this endpoint."));
        }
        log.error("Unexpected error", e);
        return ResponseEntity.status(500).body(Map.of("error", "Internal Server Error", "message", "An unexpected error occurred"));
    }

    private static String nameOf(HttpStatusCode code) {
        HttpStatus status = HttpStatus.resolve(code.value());
        return status != null ? status.getReasonPhrase() : "Error";
    }
}
