package com.intellecta.intellecta_backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** Injected instead of calling now() directly, so tests can choose the date. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
