package com.intellecta.intellecta_backend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class ClassroomPropertiesTest {

    private static final String KEY = "dGVzdC1vbmx5LWNsYXNzcm9vbS1rZXktMzItYnl0ZXM=";

    @Test
    void isConfiguredWhenEverythingIsSet() {
        assertThat(new ClassroomProperties("id", "secret", "uri", KEY).isConfigured()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(value = {
        "'',secret,uri," + KEY, "id,'',uri," + KEY, "id,secret,''," + KEY,
        "id,secret,uri,''", "id,secret,uri,c2hvcnQ=", "id,secret,uri,not-base64!"})
    void isOffWhenAnythingIsMissingOrTheKeyIsUnusable(String id, String secret, String uri, String key) {
        assertThat(new ClassroomProperties(id, secret, uri, key).isConfigured()).isFalse();
    }
}
