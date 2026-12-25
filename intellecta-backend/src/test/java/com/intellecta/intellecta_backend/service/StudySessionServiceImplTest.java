package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.support.TestClock;
import com.intellecta.intellecta_backend.dto.request.StudySessionRequest;
import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.dto.response.StudySessionResponse;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionOperations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsStudent;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudySessionServiceImplTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 3, 10, 9, 0);
    private static final LocalDate TODAY = START.toLocalDate();

    @Mock private StudySessionRepository sessionRepository;
    @Mock private UserRepository userRepository;
    @Mock private GamificationService gamificationService;
    private final TestClock clock = new TestClock(START);
    private StudySessionServiceImpl service;

    private final User user = student(1L);

    @BeforeEach
    void login() {
        service = new StudySessionServiceImpl(sessionRepository, userRepository, gamificationService,
            TransactionOperations.withoutTransaction(),
            new UserCalendar(userRepository, clock), clock);
        loginAsStudent(1L);
    }

    @AfterEach
    void logout() {
        AuthTestSupport.logout();
    }

    private StudySession storedSession() {
        StudySession session = StudySession.builder().id(30L).user(user).subject("Physics").startTime(START).build();
        when(sessionRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(session));
        return session;
    }

    private StudySession endableSession() {
        StudySession session = storedSession();
        when(sessionRepository.save(session)).thenReturn(session);
        return session;
    }

    /** Moves the clock, because the server alone decides when a session ended. */
    private StudySessionRequest endAfter(long minutes, int pomodoros) {
        StudySessionRequest request = new StudySessionRequest();
        clock.setTo(START.plusMinutes(minutes));
        request.setPomodorosCompleted(pomodoros);
        return request;
    }

    @Test
    void startCreatesAnOpenSessionForTheUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(sessionRepository.save(any(StudySession.class))).thenAnswer(call -> call.getArgument(0));
        StudySessionRequest request = new StudySessionRequest();
        request.setSubject("Physics");
        request.setDeepWork(true);
        request.setPomodorosCompleted(4);

        StudySessionResponse response = service.startSession(1L, request);

        ArgumentCaptor<StudySession> saved = ArgumentCaptor.forClass(StudySession.class);
        verify(sessionRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(response.getSubject()).isEqualTo("Physics");
        assertThat(response.getStartTime()).isEqualTo(START);
        assertThat(response.isDeepWork()).isTrue();
        assertThat(response.getPomodorosCompleted()).isZero();
        assertThat(response.getEndTime()).isNull();
        assertThat(response.getDurationMinutes()).isZero();
    }

    @Test
    void startFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startSession(1L, new StudySessionRequest())).hasMessage("User not found");
        verifyNoInteractions(sessionRepository);
    }

    @Test
    void endStoresTheResultAndReturnsNewBadges() {
        StudySession session = endableSession();
        BadgeDefinitionResponse badge = BadgeDefinitionResponse.builder().badgeKey("EARLY_BIRD").build();
        when(gamificationService.checkAndAwardBadges(1L)).thenReturn(List.of(badge));

        StudySessionResponse response = service.endSession(30L, endAfter(50, 2));

        assertThat(session.getEndTime()).isEqualTo(START.plusMinutes(50));
        assertThat(session.getPomodorosCompleted()).isEqualTo(2);
        assertThat(response.getDurationMinutes()).isEqualTo(50);
        assertThat(response.getPomodorosCompleted()).isEqualTo(2);
        assertThat(response.getNewBadges()).containsExactly(badge);
    }

    @ParameterizedTest(name = "{0} pomodoros in {1} minutes earn {2} XP")
    @CsvSource({"1, 25, 50", "3, 90, 150", "0, 1, 2", "0, 24, 48"})
    void xpIsFiftyPerPomodoroOrTwoPerMinuteWithoutOne(int pomodoros, long minutes, long earnedXp) {
        endableSession();
        user.setXp(100);

        StudySessionResponse response = service.endSession(30L, endAfter(minutes, pomodoros));

        assertThat(user.getXp()).isEqualTo(100 + earnedXp);
        assertThat(response.getXpEarned()).isEqualTo(earnedXp);
        verify(userRepository).save(user);
    }

    @Test
    void endingTwiceKeepsTheFirstResult() {
        StudySession session = endableSession();
        service.endSession(30L, endAfter(50, 2));

        StudySessionResponse again = service.endSession(30L, endAfter(75, 3));

        assertThat(user.getXp()).isEqualTo(100);
        assertThat(session.getEndTime()).isEqualTo(START.plusMinutes(50));
        assertThat(again.getXpEarned()).isEqualTo(100);
        assertThat(again.getPomodorosCompleted()).isEqualTo(2);
        verify(userRepository, times(1)).save(user);
        verify(gamificationService, times(1)).checkAndAwardBadges(1L);
    }

    @Test
    void earningXpCanRaiseTheLevel() {
        endableSession();
        user.setXp(250);
        assertThat(user.getLevel()).isEqualTo(1);

        service.endSession(30L, endAfter(25, 1));

        assertThat(user.getLevel()).isEqualTo(2);
    }

    @Test
    void sessionShorterThanAMinuteEarnsNothingAndLeavesTheStreakAlone() {
        endableSession();
        user.setStreakDays(4);
        clock.setTo(START.plusSeconds(59));

        service.endSession(30L, new StudySessionRequest());

        assertThat(user.getXp()).isZero();
        assertThat(user.getStreakDays()).isEqualTo(4);
        assertThat(user.getLastStudyDate()).isNull();
        verify(userRepository, never()).save(any());
    }

    @Test
    void endWithoutABodyClosesTheSessionNowWithoutXp() {
        StudySession session = endableSession();
        session.setPomodorosCompleted(3);
        clock.setTo(START.plusHours(1));

        service.endSession(30L, null);

        assertThat(session.getEndTime()).isEqualTo(START.plusHours(1));
        assertThat(session.getPomodorosCompleted()).isEqualTo(3);
        assertThat(user.getXp()).isZero();
        verify(userRepository, never()).save(any());
    }

    @Test
    void firstStudyDayStartsTheStreak() {
        endableSession();

        service.endSession(30L, endAfter(25, 1));

        assertThat(user.getStreakDays()).isEqualTo(1);
        assertThat(user.getLastStudyDate()).isEqualTo(TODAY);
    }

    @Test
    void studyingOnTheNextDayExtendsTheStreak() {
        endableSession();
        user.setStreakDays(4);
        user.setLastStudyDate(TODAY.minusDays(1));

        service.endSession(30L, endAfter(25, 1));

        assertThat(user.getStreakDays()).isEqualTo(5);
        assertThat(user.getLastStudyDate()).isEqualTo(TODAY);
    }

    @Test
    void studyingAgainOnTheSameDayKeepsTheStreak() {
        endableSession();
        user.setStreakDays(4);
        user.setLastStudyDate(TODAY);

        service.endSession(30L, endAfter(25, 1));

        assertThat(user.getStreakDays()).isEqualTo(4);
        assertThat(user.getLastStudyDate()).isEqualTo(TODAY);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 30})
    void missingADayResetsTheStreak(int daysSinceLastStudy) {
        endableSession();
        user.setStreakDays(4);
        user.setLastStudyDate(TODAY.minusDays(daysSinceLastStudy));

        service.endSession(30L, endAfter(25, 1));

        assertThat(user.getStreakDays()).isEqualTo(1);
        assertThat(user.getLastStudyDate()).isEqualTo(TODAY);
    }

    @Test
    void badgeFailureDoesNotPreventEndingTheSession() {
        StudySession session = endableSession();
        when(gamificationService.checkAndAwardBadges(1L)).thenThrow(new IllegalStateException("badge service down"));

        StudySessionResponse response = service.endSession(30L, endAfter(25, 1));

        assertThat(response.getNewBadges()).isEmpty();
        assertThat(user.getXp()).isEqualTo(50);
        verify(sessionRepository).save(session);
    }

    @Test
    void endFailsForUnknownSession() {
        when(sessionRepository.findByIdForUpdate(30L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.endSession(30L, endAfter(25, 1))).hasMessage("Session not found");
    }

    @Test
    void endRefusesAnotherUsersSession() {
        StudySession session = storedSession();
        loginAsStudent(2L);

        assertThatThrownBy(() -> service.endSession(30L, endAfter(25, 1))).isInstanceOf(AccessDeniedException.class);
        assertThat(session.getEndTime()).isNull();
        assertThat(user.getXp()).isZero();
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void adminMayEndAStudentsSessionAndTheStudentGetsTheXp() {
        endableSession();
        loginAsAdmin(9L);

        service.endSession(30L, endAfter(25, 1));

        assertThat(user.getXp()).isEqualTo(50);
        verify(gamificationService).checkAndAwardBadges(1L);
    }

    @Test
    void userSessionsKeepTheRepositoryOrder() {
        when(sessionRepository.findByUserIdOrderByStartTimeDesc(1L)).thenReturn(List.of(
            StudySession.builder().id(2L).startTime(START.plusDays(1)).build(),
            StudySession.builder().id(1L).startTime(START).endTime(START.plusMinutes(45)).build()));

        List<StudySessionResponse> sessions = service.getUserSessions(1L);

        assertThat(sessions).extracting(StudySessionResponse::getId).containsExactly(2L, 1L);
        assertThat(sessions).extracting(StudySessionResponse::getDurationMinutes).containsExactly(0L, 45L);
        assertThat(sessions).extracting(StudySessionResponse::getXpEarned).containsExactly(0L, 90L);
    }

    /** Each case is one minute around midnight, where the server's day (UTC) and the student's day differ. */
    @ParameterizedTest(name = "{0}: ended {1} UTC, last studied {2}")
    @CsvSource({
        "Asia/Karachi,     2026-03-10T18:59, 2026-03-10, 4, 2026-03-10",
        "Asia/Karachi,     2026-03-10T19:00, 2026-03-10, 5, 2026-03-11",
        "Asia/Karachi,     2026-03-10T19:00, 2026-03-09, 1, 2026-03-11",
        "America/New_York, 2026-03-11T03:59, 2026-03-10, 4, 2026-03-10",
        "America/New_York, 2026-03-11T04:00, 2026-03-10, 5, 2026-03-11"})
    void theStreakChangesAtTheStudentsOwnMidnight(String timeZone, LocalDateTime endedAt, LocalDate lastStudied,
                                                  int streakDays, LocalDate studyDay) {
        endableSession();
        user.setTimeZone(timeZone);
        user.setStreakDays(4);
        user.setLastStudyDate(lastStudied);
        clock.setTo(endedAt);

        service.endSession(30L, onePomodoro());

        assertThat(user.getStreakDays()).isEqualTo(streakDays);
        assertThat(user.getLastStudyDate()).isEqualTo(studyDay);
    }

    private static StudySessionRequest onePomodoro() {
        StudySessionRequest request = new StudySessionRequest();
        request.setPomodorosCompleted(1);
        return request;
    }

    /** The clocks go forward at 07:00 UTC, so the student's clock shows 01:50 at the start and 03:10 at the end. */
    @Test
    void theLengthOfASessionIsNotChangedByDaylightSaving() {
        user.setTimeZone("America/New_York");
        clock.setTo(LocalDateTime.of(2026, 3, 8, 6, 50));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(sessionRepository.save(any(StudySession.class))).thenAnswer(call -> call.getArgument(0));
        service.startSession(1L, new StudySessionRequest());
        ArgumentCaptor<StudySession> saved = ArgumentCaptor.forClass(StudySession.class);
        verify(sessionRepository).save(saved.capture());
        when(sessionRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(saved.getValue()));
        clock.setTo(LocalDateTime.of(2026, 3, 8, 7, 10));

        assertThat(service.endSession(30L, null).getDurationMinutes()).isEqualTo(20);
    }
}
