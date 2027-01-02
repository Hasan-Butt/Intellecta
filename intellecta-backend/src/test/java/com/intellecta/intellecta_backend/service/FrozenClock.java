package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.support.TestClock;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.mockito.MockSettings;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * The services read the system clock directly, so tests pin it to a Wednesday at noon.
 * That keeps them independent of the weekday and safe to run around midnight.
 * Use the constants rather than now(), and build other dates before a when(...): static java.time
 * calls are intercepted while the clock is frozen, so making one mid-stubbing confuses Mockito.
 */
class FrozenClock implements BeforeEachCallback, AfterEachCallback {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 18, 12, 0);
    static final LocalDate TODAY = NOW.toLocalDate();

    private MockedStatic<LocalDateTime> dateTimes;
    private MockedStatic<LocalDate> dates;
    private MockedStatic<YearMonth> months;

    @Override
    public void beforeEach(ExtensionContext context) {
        YearMonth thisMonth = YearMonth.from(TODAY);
        dateTimes = Mockito.mockStatic(LocalDateTime.class, realUnlessStubbed());
        dateTimes.when(LocalDateTime::now).thenReturn(NOW);
        dates = Mockito.mockStatic(LocalDate.class, realUnlessStubbed());
        dates.when(LocalDate::now).thenReturn(TODAY);
        months = Mockito.mockStatic(YearMonth.class, realUnlessStubbed());
        months.when(YearMonth::now).thenReturn(thisMonth);
    }

    @Override
    public void afterEach(ExtensionContext context) {
        months.close();
        dates.close();
        dateTimes.close();
    }

    /** For the services that ask which day it is for a user. Users without a time zone are in UTC. */
    static UserCalendar calendar() {
        return new UserCalendar(Mockito.mock(UserRepository.class), new TestClock(NOW));
    }

    private static MockSettings realUnlessStubbed() {
        return Mockito.withSettings()
            .defaultAnswer(Mockito.CALLS_REAL_METHODS)
            .strictness(Strictness.LENIENT);
    }
}
