package com.intellecta.intellecta_backend.security;

import com.intellecta.intellecta_backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenBlacklistServiceTest {

    @Mock private JwtUtil jwtUtil;
    @InjectMocks private TokenBlacklistService service;

    private Date hoursFromNow(int hours) {
        return Date.from(Instant.now().plus(Duration.ofHours(hours)));
    }

    @Test
    void onlyTheRevokedTokenIsBlacklisted() {
        when(jwtUtil.extractExpiration("revoked")).thenReturn(hoursFromNow(1));

        service.blacklist("revoked");

        assertThat(service.isBlacklisted("revoked")).isTrue();
        assertThat(service.isBlacklisted("other")).isFalse();
    }

    @Test
    void entriesAreDroppedOnceTheTokenHasExpired() {
        when(jwtUtil.extractExpiration("expired")).thenReturn(hoursFromNow(-1));
        when(jwtUtil.extractExpiration("current")).thenReturn(hoursFromNow(1));
        service.blacklist("expired");
        service.blacklist("current");

        assertThat(service.isBlacklisted("current")).isTrue();

        Map<?, ?> entries = (Map<?, ?>) ReflectionTestUtils.getField(service, "blacklist");
        assertThat(entries).hasSize(1);
    }

    @Test
    void anUnreadableTokenIsIgnored() {
        when(jwtUtil.extractExpiration("garbage")).thenThrow(new IllegalArgumentException("not a token"));

        service.blacklist("garbage");

        assertThat(service.isBlacklisted("garbage")).isFalse();
    }

    @Test
    void missingTokensAreIgnored() {
        service.blacklist(null);
        service.blacklist(" ");

        assertThat(service.isBlacklisted(null)).isFalse();
        assertThat(service.isBlacklisted(" ")).isFalse();
        verifyNoInteractions(jwtUtil);
    }
}
