package com.intellecta.intellecta_backend.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** AI settings, all from environment variables. Without a key the app runs with AI features turned off. */
@Component
public record AiProperties(
        @Value("${ai.provider:anthropic}") String provider,
        @Value("${ai.api-key:}") String apiKey,
        @Value("${ai.model:claude-opus-5-6}") String model,
        @Value("${ai.daily-limit:20}") int dailyLimit) {

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    /** Keeps the key out of logs. */
    @Override
    public String toString() {
        return "AiProperties[provider=" + provider + ", model=" + model + ", dailyLimit=" + dailyLimit + "]";
    }
}
