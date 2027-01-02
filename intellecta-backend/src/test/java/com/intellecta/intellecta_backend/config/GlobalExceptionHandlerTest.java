package com.intellecta.intellecta_backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void aFailedLoginIs401() {
        var answer = handler.handleFailedLogin(new BadCredentialsException("Invalid email or password."));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(answer.getBody()).containsEntry("message", "Invalid email or password.");
    }

    @Test
    void errorsFromLibrariesAndBugsKeepTheirDetailsInTheLog() {
        for (RuntimeException e : List.of(
                new DataIntegrityViolationException("insert into users (password) values (?)"),
                new NullPointerException("because \"user\" is null"),
                new RuntimeException("wrapped", new IllegalStateException("jdbc:postgresql://host")))) {
            var answer = handler.handleRuntime(e);

            assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            assertThat(answer.getBody()).containsEntry("message", "An unexpected error occurred");
        }
    }

    @Test
    void messagesWrittenForUsersStillReachThem() {
        assertThat(handler.handleRuntime(new RuntimeException("User not found")).getBody())
            .containsEntry("message", "User not found");
    }

    @Test
    void aChosenStatusIsKept() {
        var answer = handler.handleStatus(new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found: 4"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(answer.getBody()).containsEntry("message", "Attempt not found: 4");
    }

    @Test
    void springsOwnRefusalsKeepTheirStatus() {
        var answer = handler.handleGeneric(new HttpRequestMethodNotSupportedException("GET", List.of("POST")));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(answer.getHeaders().getAllow()).isNotEmpty();
    }
}
