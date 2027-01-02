package com.intellecta.intellecta_backend.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

/** A clock that stands still until the test moves it. */
public class TestClock extends Clock {

    private Instant now;

    public TestClock(LocalDateTime utc) {
        setTo(utc);
    }

    /** Sets the mocked clock of a Spring test. */
    public static void set(Clock mock, LocalDateTime utc) {
        TestClock time = new TestClock(utc);
        doReturn(time.instant()).when(mock).instant();
        doReturn(time.getZone()).when(mock).getZone();
        doAnswer(call -> time.withZone(call.getArgument(0))).when(mock).withZone(any());
    }

    public void setTo(LocalDateTime utc) {
        now = utc.toInstant(ZoneOffset.UTC);
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }
}
