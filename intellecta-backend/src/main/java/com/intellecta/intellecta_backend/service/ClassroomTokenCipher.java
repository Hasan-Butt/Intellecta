package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.config.ClassroomProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts Google refresh tokens before they reach the database (AES-256-GCM, new IV
 * every time). The user id is authenticated too, so a value copied onto another
 * user's row does not decrypt.
 */
@Component
@RequiredArgsConstructor
public class ClassroomTokenCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final ClassroomProperties properties;
    private final SecureRandom random = new SecureRandom();

    public String encrypt(String token, Long userId) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, iv, userId).doFinal(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(
                ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt the Google token", e);
        }
    }

    /** @throws GeneralSecurityException if the value was tampered with or the key has changed */
    public String decrypt(String stored, Long userId) throws GeneralSecurityException {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(stored);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("Stored token is not valid base64", e);
        }
        if (bytes.length <= IV_BYTES) throw new GeneralSecurityException("Stored token is too short");
        byte[] iv = new byte[IV_BYTES];
        System.arraycopy(bytes, 0, iv, 0, IV_BYTES);
        byte[] plain = cipher(Cipher.DECRYPT_MODE, iv, userId).doFinal(bytes, IV_BYTES, bytes.length - IV_BYTES);
        return new String(plain, StandardCharsets.UTF_8);
    }

    private Cipher cipher(int mode, byte[] iv, Long userId) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(mode, new SecretKeySpec(properties.encryptionKey(), "AES"), new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(("user:" + userId).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
