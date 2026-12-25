package com.intellecta.intellecta_backend.util;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private static final String EMAIL = "student1@example.com";
    private static final byte[] KEY = key('a');

    private JwtUtil jwtUtil;

    private static byte[] key(char fill) {
        byte[] bytes = new byte[64];
        Arrays.fill(bytes, (byte) fill);
        return bytes;
    }

    private static JwtUtil jwtUtilWithKey(byte[] key) {
        JwtUtil util = new JwtUtil();
        ReflectionTestUtils.setField(util, "secretString", Base64.getEncoder().encodeToString(key));
        util.init();
        return util;
    }

    private static String token(Map<String, Object> claims, Instant expiresAt) {
        return Jwts.builder().setClaims(claims).setSubject(EMAIL).setExpiration(Date.from(expiresAt))
            .signWith(Keys.hmacShaKeyFor(KEY)).compact();
    }

    private static Instant tomorrow() {
        return Instant.now().plus(Duration.ofDays(1));
    }

    @BeforeEach
    void setUp() {
        jwtUtil = jwtUtilWithKey(KEY);
    }

    @Test
    void tokenCarriesTheUsersIdentity() {
        String token = jwtUtil.generateToken(EMAIL, 42L, "ADMIN");

        assertThat(jwtUtil.extractUsername(token)).isEqualTo(EMAIL);
        assertThat(jwtUtil.extractUserId(token)).isEqualTo(42L);
        assertThat(jwtUtil.extractRole(token)).isEqualTo("ADMIN");
    }

    @Test
    void tokenLastsAsLongAsTheSevenDayCookie() {
        Instant before = Instant.now().minusSeconds(1);

        Instant expiry = jwtUtil.extractExpiration(jwtUtil.generateToken(EMAIL, 42L, "STUDENT")).toInstant();

        assertThat(expiry).isBetween(before.plus(Duration.ofDays(7)), Instant.now().plus(Duration.ofDays(7)));
    }

    @Test
    void tokenIsOnlyValidForItsOwnUser() {
        String token = jwtUtil.generateToken(EMAIL, 42L, "STUDENT");

        assertThat(jwtUtil.validateToken(token, EMAIL)).isTrue();
        assertThat(jwtUtil.validateToken(token, "someone@example.com")).isFalse();
    }

    @Test
    void expiredTokenIsRejected() {
        String expired = token(Map.of(), Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> jwtUtil.validateToken(expired, EMAIL)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String forged = jwtUtilWithKey(key('b')).generateToken(EMAIL, 42L, "ADMIN");

        assertThatThrownBy(() -> jwtUtil.extractUsername(forged)).isInstanceOf(SignatureException.class);
    }

    @Test
    void userIdMayBeStoredAsTextOrBeMissing() {
        assertThat(jwtUtil.extractUserId(token(Map.of("userId", "42"), tomorrow()))).isEqualTo(42L);
        assertThat(jwtUtil.extractUserId(token(Map.of("role", "STUDENT"), tomorrow()))).isNull();
    }
}
