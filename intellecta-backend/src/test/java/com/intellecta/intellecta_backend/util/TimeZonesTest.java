package com.intellecta.intellecta_backend.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class TimeZonesTest {

    @Test
    void anUnusableZoneFallsBackToUtc() {
        assertThat(TimeZones.orUtc(null)).isEqualTo(ZoneOffset.UTC);
        assertThat(TimeZones.orUtc("Mars/Base")).isEqualTo(ZoneOffset.UTC);
        assertThat(TimeZones.orUtc("Asia/Karachi")).isEqualTo(ZoneId.of("Asia/Karachi"));
    }

    /** New York changes its offset on 8 March 2026. Beirut skips midnight itself on 29 March 2026. */
    @ParameterizedTest
    @CsvSource({
        "Asia/Karachi,     2026-03-10, 2026-03-09T19:00",
        "America/New_York, 2026-03-08, 2026-03-08T05:00",
        "America/New_York, 2026-03-09, 2026-03-09T04:00",
        "Asia/Beirut,      2026-03-29, 2026-03-28T22:00",
        "Asia/Kathmandu,   2026-03-10, 2026-03-09T18:15"})
    void aDayStartsAtTheLocalMidnight(String zone, LocalDate day, LocalDateTime utc) {
        assertThat(TimeZones.startOfDay(day, ZoneId.of(zone))).isEqualTo(utc);
        assertThat(TimeZones.toLocal(utc, ZoneId.of(zone)).toLocalDate()).isEqualTo(day);
        assertThat(TimeZones.toLocal(utc.minusMinutes(1), ZoneId.of(zone)).toLocalDate()).isEqualTo(day.minusDays(1));
    }

    @Test
    void localTimesBecomeUtcAndBack() {
        ZoneId karachi = ZoneId.of("Asia/Karachi");
        LocalDateTime local = LocalDateTime.of(2026, 3, 10, 2, 30);

        assertThat(TimeZones.toUtc(local, karachi)).isEqualTo(LocalDateTime.of(2026, 3, 9, 21, 30));
        assertThat(TimeZones.toLocal(TimeZones.toUtc(local, karachi), karachi)).isEqualTo(local);
    }
}
