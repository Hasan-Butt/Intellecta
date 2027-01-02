package com.intellecta.intellecta_backend.util;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Every time in the database is UTC. These helpers turn it into a user's own clock and calendar,
 * which decide the day, the week and the hour something happened for that user.
 */
public final class TimeZones {

    private TimeZones() {}

    /** Checks an IANA name such as "Asia/Karachi" that came from a browser. */
    public static String valid(String timeZone) {
        try {
            return ZoneId.of(timeZone).getId();
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + timeZone);
        }
    }

    public static ZoneId orUtc(String timeZone) {
        try {
            return timeZone == null ? ZoneOffset.UTC : ZoneId.of(timeZone);
        } catch (DateTimeException e) {
            return ZoneOffset.UTC;
        }
    }

    public static LocalDateTime toLocal(LocalDateTime utc, ZoneId zone) {
        return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime();
    }

    public static LocalDateTime toUtc(LocalDateTime local, ZoneId zone) {
        return local.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    /** The moment a day begins in the zone, as UTC. */
    public static LocalDateTime startOfDay(LocalDate day, ZoneId zone) {
        return day.atStartOfDay(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
