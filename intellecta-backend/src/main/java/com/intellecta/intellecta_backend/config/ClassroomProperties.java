package com.intellecta.intellecta_backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * Google Classroom settings. All of them come from environment variables; see
 * docs/google-classroom-setup.md. When any is missing the app still starts and the
 * feature reports itself as not configured.
 */
@Slf4j
@Component
public class ClassroomProperties {

    private static final int AES_256_KEY_BYTES = 32;

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final byte[] encryptionKey;

    public ClassroomProperties(
            @Value("${google.classroom.client-id:}") String clientId,
            @Value("${google.classroom.client-secret:}") String clientSecret,
            @Value("${google.classroom.redirect-uri:}") String redirectUri,
            @Value("${google.classroom.token-encryption-key:}") String encryptionKey) {
        this.clientId = clientId.trim();
        this.clientSecret = clientSecret.trim();
        this.redirectUri = redirectUri.trim();
        this.encryptionKey = decodeKey(encryptionKey.trim());
    }

    public boolean isConfigured() {
        return !clientId.isEmpty() && !clientSecret.isEmpty() && !redirectUri.isEmpty() && encryptionKey != null;
    }

    public String clientId() { return clientId; }

    public String clientSecret() { return clientSecret; }

    public String redirectUri() { return redirectUri; }

    public byte[] encryptionKey() { return encryptionKey.clone(); }

    private static byte[] decodeKey(String base64) {
        if (base64.isEmpty()) return null;
        try {
            byte[] key = Base64.getDecoder().decode(base64);
            if (key.length == AES_256_KEY_BYTES) return key;
        } catch (IllegalArgumentException e) {
            // Reported below, without the value.
        }
        log.error("GOOGLE_CLASSROOM_TOKEN_ENCRYPTION_KEY must be 32 random bytes in base64. Google Classroom is turned off.");
        return null;
    }
}
