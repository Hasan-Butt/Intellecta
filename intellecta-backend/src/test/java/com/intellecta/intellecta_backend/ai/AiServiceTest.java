package com.intellecta.intellecta_backend.ai;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Limits are covered by PracticeQuizFlowTest, which needs a database. */
class AiServiceTest {

    private final AiUsageRepository usage = mock(AiUsageRepository.class);
    private final AiProvider provider = mock(AiProvider.class);

    private AiService service(String providerId, String key) {
        when(provider.id()).thenReturn("anthropic");
        return new AiService(new AiProperties(providerId, key, "model", 20), List.of(provider), usage, Clock.systemUTC());
    }

    @Test
    void withoutAKeyTheFeatureIsOffAndNothingIsCounted() {
        AiService service = service("anthropic", " ");

        assertThat(service.status(1L).available()).isFalse();
        assertNotConfigured(service);
    }

    @Test
    void anUnknownProviderIsReportedAsNotConfigured() {
        assertNotConfigured(service("typo", "key"));
    }

    @Test
    void theKeyIsNotPrinted() {
        assertThat(new AiProperties("anthropic", "secret-key", "model", 20).toString()).doesNotContain("secret-key");
    }

    private void assertNotConfigured(AiService service) {
        assertThatThrownBy(() -> service.generate(1L, new AiRequest<>("", "", String.class)))
            .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getCode()).isEqualTo("AI_NOT_CONFIGURED"));
        verify(provider, never()).generate(any());
        verify(usage, never()).countRequest(any(), any(), anyInt());
    }
}
