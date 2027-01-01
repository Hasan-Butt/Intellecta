package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.config.ClassroomProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class ClassroomOAuthStateTest {

    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");

    private static ClassroomOAuthState at(Instant now) {
        return new ClassroomOAuthState(new ClassroomProperties("id", "secret", "http://localhost/callback",
            Base64.getEncoder().encodeToString("k".repeat(32).getBytes())), Clock.fixed(now, ZoneOffset.UTC));
    }

    private final String state = at(NOW).issue(7L);

    @Test
    void acceptsTheSameUserUntilItExpires() {
        assertThat(at(NOW.plus(Duration.ofMinutes(9))).isValid(state, 7L)).isTrue();
        assertThat(at(NOW.plus(ClassroomOAuthState.LIFETIME)).isValid(state, 7L)).isFalse();
    }

    @Test
    void rejectsAStateIssuedToSomeoneElse() {
        assertThat(at(NOW).isValid(state, 8L)).isFalse();
    }

    @Test
    void rejectsAChangedUserOrExpiry() {
        String[] parts = state.split("\\.");
        assertThat(at(NOW).isValid("8." + parts[1] + "." + parts[2], 8L)).isFalse();
        assertThat(at(NOW).isValid("7.99999999999." + parts[2], 7L)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x", "7.1", "7.abc.def", "..", "7.1.2.3"})
    void rejectsMalformedValues(String malformed) {
        assertThat(at(NOW).isValid(malformed, 7L)).isFalse();
    }
}
