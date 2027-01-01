package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.config.ClassroomProperties;
import org.junit.jupiter.api.Test;

import java.security.GeneralSecurityException;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClassroomTokenCipherTest {

    private final ClassroomTokenCipher cipher = cipherWithKey("a".repeat(32));

    private static ClassroomTokenCipher cipherWithKey(String key) {
        return new ClassroomTokenCipher(new ClassroomProperties("id", "secret", "http://localhost/callback",
            Base64.getEncoder().encodeToString(key.getBytes())));
    }

    @Test
    void decryptsWhatItEncrypted() throws Exception {
        String stored = cipher.encrypt("1//refresh-token", 7L);

        assertThat(stored).doesNotContain("refresh-token");
        assertThat(cipher.decrypt(stored, 7L)).isEqualTo("1//refresh-token");
    }

    @Test
    void encryptingTheSameTokenTwiceGivesDifferentValues() {
        assertThat(cipher.encrypt("token", 7L)).isNotEqualTo(cipher.encrypt("token", 7L));
    }

    @Test
    void rejectsAValueCopiedFromAnotherUser() {
        String stored = cipher.encrypt("token", 7L);
        assertThatThrownBy(() -> cipher.decrypt(stored, 8L)).isInstanceOf(GeneralSecurityException.class);
    }

    @Test
    void rejectsAnotherKeyAndDamagedValues() {
        String stored = cipher.encrypt("token", 7L);
        byte[] damaged = Base64.getDecoder().decode(stored);
        damaged[damaged.length - 1] ^= 1;

        assertThatThrownBy(() -> cipherWithKey("b".repeat(32)).decrypt(stored, 7L)).isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> cipher.decrypt(Base64.getEncoder().encodeToString(damaged), 7L)).isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> cipher.decrypt("not base64!", 7L)).isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> cipher.decrypt("AAAA", 7L)).isInstanceOf(GeneralSecurityException.class);
    }
}
