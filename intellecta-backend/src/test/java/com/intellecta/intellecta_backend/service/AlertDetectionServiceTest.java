package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.event.UserLoginEvent;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.SystemAlert;
import com.intellecta.intellecta_backend.repository.QuizAttemptRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.SystemAlertRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.service.FrozenClock.NOW;
import static com.intellecta.intellecta_backend.service.FrozenClock.TODAY;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, FrozenClock.class})
class AlertDetectionServiceTest {

    @Mock private SystemAlertRepository alertRepository;
    @Mock private StudySessionRepository studySessionRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @InjectMocks private AlertDetectionService service;

    private SystemAlert activeAlert(String key, String type) {
        return SystemAlert.builder().id(1L).alertKey(key).alertType(type).title("Old title").build();
    }

    private SystemAlert savedAlert() {
        ArgumentCaptor<SystemAlert> saved = ArgumentCaptor.forClass(SystemAlert.class);
        verify(alertRepository).save(saved.capture());
        return saved.getValue();
    }

    private void assertResolved(SystemAlert alert) {
        assertThat(alert.isResolved()).isTrue();
        assertThat(alert.getAlertType()).isEqualTo("RESOLVED");
        verify(alertRepository).save(alert);
    }

    private void assertUntouched(SystemAlert alert) {
        assertThat(alert.isResolved()).isFalse();
        verify(alertRepository, never()).save(any());
    }

    @Nested
    class UnusualLogin {

        private UserLoginEvent loginAt(String time) {
            return new UserLoginEvent(this, student(1L), TODAY.atTime(LocalTime.parse(time)));
        }

        @ParameterizedTest
        @ValueSource(strings = {"00:00", "04:59"})
        void aLoginAtNightRaisesAWarning(String time) {
            service.onUserLogin(loginAt(time));

            SystemAlert alert = savedAlert();
            assertThat(alert.getAlertKey()).isEqualTo("LOGIN_ANOMALY:student1@example.com");
            assertThat(alert.getAlertType()).isEqualTo("WARNING");
            assertThat(alert.getAlertTime()).isEqualTo(NOW);
            assertThat(alert.isResolved()).isFalse();
            assertThat(alert.getDescription()).contains("student1", "login at " + time);
        }

        @ParameterizedTest
        @ValueSource(strings = {"05:00", "23:59"})
        void aLoginAtAnyOtherTimeIsNormal(String time) {
            service.onUserLogin(loginAt(time));

            verify(alertRepository, never()).save(any());
        }

        @Test
        void nightIsJudgedOnTheUsersOwnClock() {
            User user = student(1L);
            user.setTimeZone("Asia/Karachi");

            service.onUserLogin(new UserLoginEvent(this, user, TODAY.atTime(4, 0))); // 09:00 in Karachi
            verify(alertRepository, never()).save(any());

            service.onUserLogin(new UserLoginEvent(this, user, TODAY.atTime(20, 30)));
            assertThat(savedAlert().getDescription()).contains("login at 01:30");
        }

        @Test
        void aSecondLoginWithinSixHoursIsNotReportedAgain() {
            when(alertRepository.existsByAlertKeyAndResolvedFalseAndAlertTimeAfter(
                "LOGIN_ANOMALY:student1@example.com", NOW.minusHours(6))).thenReturn(true);

            service.onUserLogin(loginAt("02:00"));

            verify(alertRepository, never()).save(any());
        }
    }

    @Nested
    class ConcurrentSessions {

        private static final String KEY = "CONCURRENT_SESSIONS_SPIKE";

        /** 84 completed sessions a week count as one session per hour. */
        private void sessions(int open, int completed, LocalDateTime completedAt) {
            List<StudySession> sessions = new ArrayList<>();
            for (int i = 0; i < open; i++) {
                sessions.add(StudySession.builder().startTime(NOW.minusMinutes(10)).build());
            }
            for (int i = 0; i < completed; i++) {
                sessions.add(StudySession.builder().startTime(completedAt).endTime(completedAt.plusHours(1)).build());
            }
            when(studySessionRepository.findAll()).thenReturn(sessions);
        }

        @Test
        void aSpikeAboveTheWeeklyBaselineRaisesAWarning() {
            sessions(16, 840, NOW.minusDays(7));

            service.checkConcurrentSessionsSpike();

            SystemAlert alert = savedAlert();
            assertThat(alert.getAlertKey()).isEqualTo(KEY);
            assertThat(alert.getAlertType()).isEqualTo("WARNING");
            assertThat(alert.getTitle()).contains("hit 16", "60% above weekly average");
        }

        @Test
        void sessionsOlderThanAWeekDoNotRaiseTheBaseline() {
            sessions(16, 1_680, NOW.minusDays(7).minusMinutes(1));

            service.checkConcurrentSessionsSpike();

            assertThat(savedAlert().getTitle()).contains("hit 16");
        }

        @ParameterizedTest
        @CsvSource({"5,0", "15,840"})
        void reachingTheThresholdIsNotYetASpike(int open, int completed) {
            sessions(open, completed, NOW.minusDays(1));

            service.checkConcurrentSessionsSpike();

            verify(alertRepository, never()).save(any());
        }

        @Test
        void anOngoingSpikeIsReportedOnce() {
            SystemAlert active = activeAlert(KEY, "WARNING");
            sessions(16, 840, NOW.minusDays(1));
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse(KEY)).thenReturn(Optional.of(active));

            service.checkConcurrentSessionsSpike();

            assertUntouched(active);
        }

        @Test
        void theAlertResolvesOnceUsageIsBackToNormal() {
            SystemAlert active = activeAlert(KEY, "WARNING");
            sessions(12, 840, NOW.minusDays(1));
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse(KEY)).thenReturn(Optional.of(active));

            service.checkConcurrentSessionsSpike();

            assertResolved(active);
        }

        @Test
        void theAlertStaysWhileUsageIsStillElevated() {
            SystemAlert active = activeAlert(KEY, "WARNING");
            sessions(13, 840, NOW.minusDays(1));
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse(KEY)).thenReturn(Optional.of(active));

            service.checkConcurrentSessionsSpike();

            assertUntouched(active);
        }
    }

    @Nested
    class QuizFailures {

        private List<QuizAttempt> attempts(Quiz quiz, int failed, int passed, LocalDateTime startTime) {
            List<QuizAttempt> attempts = new ArrayList<>();
            for (int i = 0; i < failed + passed; i++) {
                attempts.add(QuizAttempt.builder().quiz(quiz).score(i < failed ? 5 : 6).totalQuestions(10)
                    .graded(true).startTime(startTime).build());
            }
            return attempts;
        }

        private Quiz oop() {
            return Quiz.builder().category("OOP").topic("Inheritance").build();
        }

        private void failureAlertIsActiveFor(SystemAlert alert) {
            when(alertRepository.findByAlertKeyStartingWithAndResolvedFalse("QUIZ_FAILURE:"))
                .thenReturn(List.of(alert));
        }

        @Test
        void aSeventyPercentFailureRateRaisesAWarning() {
            List<QuizAttempt> attempts = attempts(oop(), 7, 3, NOW.minusDays(30));
            when(quizAttemptRepository.findAll()).thenReturn(attempts);

            service.checkQuizFailureRates();

            SystemAlert alert = savedAlert();
            assertThat(alert.getAlertKey()).isEqualTo("QUIZ_FAILURE:OOP");
            assertThat(alert.getAlertType()).isEqualTo("WARNING");
            assertThat(alert.getDescription()).contains("70.0% of 10 attempts");
        }

        @ParameterizedTest
        @CsvSource({"6,4", "9,0"})
        void aLowerRateOrASmallSampleIsNotReported(int failed, int passed) {
            when(quizAttemptRepository.findAll()).thenReturn(attempts(oop(), failed, passed, NOW.minusDays(1)));

            service.checkQuizFailureRates();

            verify(alertRepository, never()).save(any());
        }

        @Test
        void attemptsOlderThanThirtyDaysOrWithoutAScoreAreIgnored() {
            List<QuizAttempt> attempts = attempts(oop(), 20, 0, NOW.minusDays(30).minusMinutes(1));
            for (int i = 0; i < 20; i++) {
                attempts.add(QuizAttempt.builder().quiz(oop()).startTime(NOW).build());
                attempts.add(QuizAttempt.builder().quiz(oop()).startTime(NOW).score(0).totalQuestions(0).build());
            }
            when(quizAttemptRepository.findAll()).thenReturn(attempts);

            service.checkQuizFailureRates();

            verify(alertRepository, never()).save(any());
        }

        @Test
        void quizzesWithoutACategoryAreGroupedByTopicOrAsGeneral() {
            List<QuizAttempt> attempts =
                attempts(Quiz.builder().category(" ").topic("Inheritance").build(), 10, 0, NOW);
            attempts.addAll(attempts(null, 10, 0, NOW));
            when(quizAttemptRepository.findAll()).thenReturn(attempts);

            service.checkQuizFailureRates();

            ArgumentCaptor<SystemAlert> saved = ArgumentCaptor.forClass(SystemAlert.class);
            verify(alertRepository, times(2)).save(saved.capture());
            assertThat(saved.getAllValues()).extracting(SystemAlert::getAlertKey)
                .containsExactlyInAnyOrder("QUIZ_FAILURE:Inheritance", "QUIZ_FAILURE:General");
        }

        @Test
        void anActiveAlertIsNotDuplicated() {
            SystemAlert active = activeAlert("QUIZ_FAILURE:OOP", "WARNING");
            failureAlertIsActiveFor(active);
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse("QUIZ_FAILURE:OOP"))
                .thenReturn(Optional.of(active));
            when(quizAttemptRepository.findAll()).thenReturn(attempts(oop(), 10, 0, NOW));

            service.checkQuizFailureRates();

            assertUntouched(active);
        }

        @ParameterizedTest
        @CsvSource({"5,5", "3,0", "0,0"})
        void anAlertResolvesWhenTheRateDropsOrTheSampleShrinks(int failed, int passed) {
            SystemAlert active = activeAlert("QUIZ_FAILURE:OOP", "WARNING");
            failureAlertIsActiveFor(active);
            when(quizAttemptRepository.findAll()).thenReturn(attempts(oop(), failed, passed, NOW));

            service.checkQuizFailureRates();

            assertResolved(active);
        }

        @Test
        void anAlertStaysBetweenTheClearingAndRaisingThresholds() {
            SystemAlert active = activeAlert("QUIZ_FAILURE:OOP", "WARNING");
            failureAlertIsActiveFor(active);
            when(quizAttemptRepository.findAll()).thenReturn(attempts(oop(), 6, 4, NOW));

            service.checkQuizFailureRates();

            assertUntouched(active);
        }
    }

    @Nested
    class ExcessiveStudyHours {

        private StudySession session(long userId, int hoursAgo, int minutes) {
            LocalDateTime start = NOW.minusHours(hoursAgo);
            return StudySession.builder().user(student(userId)).startTime(start).endTime(start.plusMinutes(minutes))
                .build();
        }

        @Test
        void twelveHoursInADayAreFlaggedPerStudent() {
            when(studySessionRepository.findAll()).thenReturn(List.of(
                session(1L, 24, 400), session(1L, 12, 320),
                session(2L, 20, 719)));

            service.checkExcessiveStudyHours();

            SystemAlert alert = savedAlert();
            assertThat(alert.getAlertKey()).isEqualTo("EXCESSIVE_STUDY_HOURS");
            assertThat(alert.getTitle()).startsWith("1 student flagged");
        }

        @Test
        void severalStudentsShareOneAlert() {
            when(studySessionRepository.findAll()).thenReturn(List.of(session(1L, 20, 800), session(2L, 20, 720)));

            service.checkExcessiveStudyHours();

            assertThat(savedAlert().getTitle()).startsWith("2 students flagged");
        }

        @Test
        void olderAndUnfinishedSessionsAreIgnored() {
            when(studySessionRepository.findAll()).thenReturn(List.of(
                session(1L, 25, 900),
                StudySession.builder().user(student(2L)).startTime(NOW.minusHours(20)).build()));

            service.checkExcessiveStudyHours();

            verify(alertRepository, never()).save(any());
        }

        @Test
        void aRecentAlertIsNotRepeated() {
            when(alertRepository.existsByAlertKeyAndResolvedFalseAndAlertTimeAfter(
                "EXCESSIVE_STUDY_HOURS", NOW.minusHours(23))).thenReturn(true);

            service.checkExcessiveStudyHours();

            verify(studySessionRepository, never()).findAll();
            verify(alertRepository, never()).save(any());
        }
    }

    @Nested
    class StorageUtilization {

        private static final String KEY = "STORAGE_UTILIZATION";

        @TempDir private Path uploads;

        private void uploadsUse(int bytes, long capacity) throws IOException {
            Path folder = Files.createDirectory(uploads.resolve("notes"));
            Files.write(folder.resolve("file.pdf"), new byte[bytes]);
            configure(uploads, capacity);
        }

        private void configure(Path folder, long capacity) {
            ReflectionTestUtils.setField(service, "uploadPath", folder.toString());
            ReflectionTestUtils.setField(service, "storageMaxBytes", capacity);
        }

        /** The service also looks at the real disk, which must not be nearly full for a plain warning. */
        private void assumeEnoughFreeDisk() {
            var disk = uploads.toFile();
            assumeTrue(disk.getFreeSpace() * 100.0 / disk.getTotalSpace() >= 5.0);
        }

        @Test
        void ninetyPercentIsCritical() throws IOException {
            uploadsUse(900, 1_000);

            service.checkStorageUtilization();

            SystemAlert alert = savedAlert();
            assertThat(alert.getAlertKey()).isEqualTo(KEY);
            assertThat(alert.getAlertType()).isEqualTo("CRITICAL");
            assertThat(alert.getDescription()).contains("at 90%");
        }

        @ParameterizedTest
        @ValueSource(ints = {800, 899})
        void eightyPercentIsAWarning(int bytes) throws IOException {
            assumeEnoughFreeDisk();
            uploadsUse(bytes, 1_000);

            service.checkStorageUtilization();

            assertThat(savedAlert().getAlertType()).isEqualTo("WARNING");
        }

        @Test
        void aWarningEscalatesToCritical() throws IOException {
            SystemAlert active = activeAlert(KEY, "WARNING");
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse(KEY)).thenReturn(Optional.of(active));
            uploadsUse(950, 1_000);

            service.checkStorageUtilization();

            assertThat(savedAlert()).isSameAs(active);
            assertThat(active.getAlertType()).isEqualTo("CRITICAL");
            assertThat(active.getTitle()).contains("90%");
            assertThat(active.getAlertTime()).isEqualTo(NOW);
        }

        @Test
        void anUnchangedConditionIsNotReportedAgain() throws IOException {
            SystemAlert active = activeAlert(KEY, "CRITICAL");
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse(KEY)).thenReturn(Optional.of(active));
            uploadsUse(950, 1_000);

            service.checkStorageUtilization();

            assertUntouched(active);
        }

        @Test
        void theAlertResolvesWhenThereIsNothingStored() {
            SystemAlert active = activeAlert(KEY, "CRITICAL");
            when(alertRepository.findFirstByAlertKeyAndResolvedFalse(KEY)).thenReturn(Optional.of(active));
            configure(uploads.resolve("missing"), 1_000);

            service.checkStorageUtilization();

            assertResolved(active);
        }

        @Test
        void aMissingFolderRaisesNothing() {
            configure(uploads.resolve("missing"), 1_000);

            service.checkStorageUtilization();

            verify(alertRepository, never()).save(any());
        }
    }
}
