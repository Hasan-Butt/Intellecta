package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.config.ClassroomProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

/**
 * The OAuth "state" value: proves that the student who comes back from Google is the
 * one who left, so nobody can attach their own Google account to someone else's login.
 * It is signed and expires, so nothing has to be stored on the server.
 */
@Component
@RequiredArgsConstructor
public class ClassroomOAuthState {

    static final Duration LIFETIME = Duration.ofMinutes(10);

    private final ClassroomProperties properties;
    private final Clock clock;

    public String issue(Long userId) {
        String payload = userId + "." + clock.instant().plus(LIFETIME).getEpochSecond();
        return payload + "." + sign(payload);
    }

    public boolean isValid(String state, Long userId) {
        String[] parts = state.split("\\.");
        if (parts.length != 3) return false;
        byte[] expected = sign(parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, parts[2].getBytes(StandardCharsets.UTF_8))) return false;
        return parts[0].equals(String.valueOf(userId))
            && clock.instant().getEpochSecond() < Long.parseLong(parts[1]);
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.encryptionKey(), "HmacSHA256"));
            byte[] signature = mac.doFinal(("classroom-oauth-state:" + payload).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signature);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not sign the OAuth state", e);
        }
    }
}
