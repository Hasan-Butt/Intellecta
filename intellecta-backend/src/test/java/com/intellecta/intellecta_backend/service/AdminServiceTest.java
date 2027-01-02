package com.intellecta.intellecta_backend.service;

import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import com.intellecta.intellecta_backend.support.AuthTestSupport;
import org.mockito.Spy;
import com.intellecta.intellecta_backend.dto.request.AddAppRuleRequestDto;
import com.intellecta.intellecta_backend.dto.request.ConfigDeployRequestDto;
import com.intellecta.intellecta_backend.dto.request.UserCreateRequestDto;
import com.intellecta.intellecta_backend.dto.request.UserPasswordResetRequestDto;
import com.intellecta.intellecta_backend.dto.request.UserUpdateRequestDto;
import com.intellecta.intellecta_backend.dto.response.AdminDashboardDto;
import com.intellecta.intellecta_backend.dto.response.AlertSummaryDto;
import com.intellecta.intellecta_backend.dto.response.AnalyticsDto;
import com.intellecta.intellecta_backend.dto.response.AppRuleDto;
import com.intellecta.intellecta_backend.dto.response.AuditLogDto;
import com.intellecta.intellecta_backend.dto.response.DistractionSourceDto;
import com.intellecta.intellecta_backend.dto.response.ModeratorStatusDto;
import com.intellecta.intellecta_backend.dto.response.MonthlyScoreDto;
import com.intellecta.intellecta_backend.dto.response.PerformanceTrendDto;
import com.intellecta.intellecta_backend.dto.response.StudentPerformanceDto;
import com.intellecta.intellecta_backend.dto.response.SubjectPerformanceDto;
import com.intellecta.intellecta_backend.dto.response.SystemConfigDto;
import com.intellecta.intellecta_backend.dto.response.SystemIntegrityDto;
import com.intellecta.intellecta_backend.dto.response.UserResponseDto;
import com.intellecta.intellecta_backend.dto.response.UserStatsDto;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.AppGovernanceRule;
import com.intellecta.intellecta_backend.model.DistractionEntry;
import com.intellecta.intellecta_backend.model.Quiz;
import com.intellecta.intellecta_backend.model.QuizAttempt;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.SystemAlert;
import com.intellecta.intellecta_backend.model.SystemConfig;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.AppGovernanceRuleRepository;
import com.intellecta.intellecta_backend.repository.DistractionRepository;
import com.intellecta.intellecta_backend.repository.QuizAttemptRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.SystemAlertRepository;
import com.intellecta.intellecta_backend.repository.SystemConfigRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.doReturn;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.loginAsAdmin;
import static com.intellecta.intellecta_backend.service.FrozenClock.NOW;
import static com.intellecta.intellecta_backend.service.FrozenClock.TODAY;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, FrozenClock.class})
class AdminServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private StudySessionRepository studySessionRepository;
    @Mock private SystemAlertRepository systemAlertRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private SystemConfigRepository systemConfigRepository;
    @Mock private AppGovernanceRuleRepository appGovernanceRuleRepository;
    @Mock private DistractionRepository distractionRepository;
    @Spy private UserCalendar userCalendar = FrozenClock.calendar();
    @InjectMocks private AdminService service;

    @BeforeEach
    void login() {
        loginAsAdmin(9L);
    }

    @AfterEach
    void logout() {
        AuthTestSupport.logout();
    }

    private void adminIsIn(String timeZone) {
        doReturn(ZoneId.of(timeZone)).when(userCalendar).zone(9L);
    }

    private static User active(User user) {
        user.setStatus("Active");
        return user;
    }

    private static User admin(long id) {
        User user = active(student(id));
        user.setRole(UserRoles.ADMIN);
        return user;
    }

    private static StudySession session(String subject, LocalDateTime start, int minutes) {
        return StudySession.builder().user(student(1L)).subject(subject).startTime(start)
            .endTime(start.plusMinutes(minutes)).build();
    }

    private static StudySession openSession(LocalDateTime start) {
        return StudySession.builder().user(student(1L)).subject("Physics").startTime(start).build();
    }

    /** One graded attempt per percentage, oldest first, all within the last month. */
    private static List<QuizAttempt> graded(User user, int... percentages) {
        List<QuizAttempt> attempts = new ArrayList<>();
        for (int i = 0; i < percentages.length; i++) {
            attempts.add(QuizAttempt.builder().user(user).quiz(Quiz.builder().category("OOP").build())
                .score(percentages[i]).totalQuestions(100).graded(true)
                .startTime(NOW.minusDays(percentages.length - i)).build());
        }
        return attempts;
    }

    private static QuizAttempt ungraded(User user) {
        return QuizAttempt.builder().user(user).quiz(Quiz.builder().category("OOP").build())
            .score(0).totalQuestions(100).startTime(NOW).build();
    }

    private void usersExist(User... users) {
        when(userRepository.findAll()).thenReturn(List.of(users));
    }

    private void sessionsExist(StudySession... sessions) {
        when(studySessionRepository.findAll()).thenReturn(List.of(sessions));
    }

    @Nested
    class UserManagement {

        private final Pageable page = PageRequest.of(0, 10);

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = " ")
        void listsEveryoneWithoutASearch(String search) {
            User googleUser = student(2L);
            googleUser.setPassword(null);
            when(userRepository.findAll(page)).thenReturn(new PageImpl<>(List.of(student(1L), googleUser)));

            assertThat(service.getAllUsers(search, page).getContent())
                .extracting(UserResponseDto::getId, UserResponseDto::getRole, UserResponseDto::isHasPassword)
                .containsExactly(tuple(1L, "STUDENT", true), tuple(2L, "STUDENT", false));
        }

        @Test
        void searchesUsernameAndEmail() {
            when(userRepository.findByUsernameContainingIgnoreCaseOrEmailContainingIgnoreCase("ada", "ada", page))
                .thenReturn(new PageImpl<>(List.of(student(1L))));

            assertThat(service.getAllUsers("ada", page).getContent()).hasSize(1);
        }

        @Test
        void createStoresAnActiveUserWithAHashedPassword() {
            when(passwordEncoder.encode("password")).thenReturn("hashed");
            when(userRepository.save(any(User.class))).then(returnsFirstArg());

            UserResponseDto created =
                service.createUser(new UserCreateRequestDto("ada", "ada@example.com", "password", "admin"));

            assertThat(created.getUsername()).isEqualTo("ada");
            assertThat(created.getEmail()).isEqualTo("ada@example.com");
            assertThat(created.getRole()).isEqualTo("ADMIN");
            assertThat(created.getStatus()).isEqualTo("Active");
            ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(saved.capture());
            assertThat(saved.getValue().getPassword()).isEqualTo("hashed");
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = "superuser")
        void createFallsBackToTheStudentRole(String role) {
            when(userRepository.save(any(User.class))).then(returnsFirstArg());

            assertThat(service.createUser(new UserCreateRequestDto("ada", "ada@example.com", "pw", role)).getRole())
                .isEqualTo("STUDENT");
        }

        @Test
        void createRejectsATakenEmail() {
            when(userRepository.existsByEmail("ada@example.com")).thenReturn(true);

            assertThatThrownBy(() ->
                service.createUser(new UserCreateRequestDto("ada", "ada@example.com", "pw", "STUDENT")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("already registered");
            verify(userRepository, never()).save(any());
        }

        @Test
        void updateAppliesTheProvidedFields() {
            User user = active(student(1L));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(userRepository.save(user)).thenReturn(user);

            UserResponseDto updated = service.updateUser(1L, new UserUpdateRequestDto("ada", "admin", "Inactive"));

            assertThat(updated.getUsername()).isEqualTo("ada");
            assertThat(updated.getRole()).isEqualTo("ADMIN");
            assertThat(updated.getStatus()).isEqualTo("Inactive");
        }

        @Test
        void updateIgnoresBlankAndInvalidFields() {
            User user = active(student(1L));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(userRepository.save(user)).thenReturn(user);

            UserResponseDto updated = service.updateUser(1L, new UserUpdateRequestDto(" ", "superuser", ""));

            assertThat(updated.getUsername()).isEqualTo("student1");
            assertThat(updated.getRole()).isEqualTo("STUDENT");
            assertThat(updated.getStatus()).isEqualTo("Active");
        }

        @Test
        void deleteOnlyDeactivatesTheUser() {
            User user = active(student(1L));
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));

            service.deleteUser(1L);

            assertThat(user.getStatus()).isEqualTo("Inactive");
            verify(userRepository).save(user);
            verify(userRepository, never()).delete(any());
        }

        @Test
        void resetPasswordStoresTheNewHash() {
            User user = student(1L);
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));
            when(passwordEncoder.encode("new-password")).thenReturn("new-hash");

            service.resetPassword(1L, new UserPasswordResetRequestDto("new-password", "new-password"));

            assertThat(user.getPassword()).isEqualTo("new-hash");
            verify(userRepository).save(user);
        }

        @Test
        void resetPasswordRejectsAMismatch() {
            User user = student(1L);
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.resetPassword(1L, new UserPasswordResetRequestDto("one", "two")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("does not match");
            assertThat(user.getPassword()).isEqualTo("hashed");
            verify(userRepository, never()).save(any());
        }

        @Test
        void resetPasswordIsNotOfferedForGoogleAccounts() {
            User googleUser = student(1L);
            googleUser.setPassword(null);
            when(userRepository.findById(1L)).thenReturn(Optional.of(googleUser));

            assertThatThrownBy(() -> service.resetPassword(1L, new UserPasswordResetRequestDto("one", "one")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Google-linked");
            verify(userRepository, never()).save(any());
        }

        @Test
        void changesFailForUnknownUser() {
            when(userRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateUser(1L, new UserUpdateRequestDto("a", null, null)))
                .hasMessage("User not found");
            assertThatThrownBy(() -> service.deleteUser(1L)).hasMessage("User not found");
            assertThatThrownBy(() -> service.resetPassword(1L, new UserPasswordResetRequestDto("a", "a")))
                .hasMessage("User not found");
        }

        @Test
        void csvExportQuotesSpecialCharacters() {
            User tricky = student(2L);
            tricky.setUsername("Lovelace, \"Ada\"");
            tricky.setRole(null);
            usersExist(active(student(1L)), tricky);

            assertThat(service.exportUsersCsv()).isEqualTo("""
                ID,Username,Email,Role,Status
                1,student1,student1@example.com,STUDENT,Active
                2,"Lovelace, ""Ada""\",student2@example.com,,
                """);
        }

        @Test
        void interventionReportsTheNumberOfStudents() {
            usersExist(student(1L), student(2L), admin(9L));

            assertThat(service.triggerIntervention()).contains("2 students");
        }
    }

    @Nested
    class UserStats {

        @Test
        void countsUsersByRoleAndStatus() {
            usersExist(active(student(1L)), student(2L), admin(9L));

            UserStatsDto stats = service.getUserStats();

            assertThat(stats.getTotalStudents()).isEqualTo(2);
            assertThat(stats.getTotalActiveUsers()).isEqualTo(1);
            assertThat(stats.getTotalAdmins()).isEqualTo(1);
            assertThat(stats.getDbLatency()).matches("\\d+ms");
        }

        @Test
        void anEmptyPlatformHasNeutralLabels() {
            UserStatsDto stats = service.getUserStats();

            assertThat(stats.getAvgFocusScore()).isZero();
            assertThat(stats.getFocusTrendLabel()).isEqualTo("Low engagement");
            assertThat(stats.getUserGrowthLabel()).isEqualTo("Same as last week");
            assertThat(stats.getSessionTrendLabel()).isEqualTo("Stable");
            assertThat(stats.getLastMaintenance()).isEqualTo("Not recorded");
        }

        @ParameterizedTest
        @CsvSource({"60,60,5.0,Moderate", "60,600,7.5,High focus", "24,24,2.0,Low engagement"})
        void focusScoreAveragesSessionsCappedAtTen(int first, int second, double score, String label) {
            sessionsExist(session("Physics", NOW.minusDays(1), first), session("Physics", NOW.minusDays(1), second),
                openSession(NOW));

            UserStatsDto stats = service.getUserStats();

            assertThat(stats.getAvgFocusScore()).isEqualTo(score);
            assertThat(stats.getFocusTrendLabel()).isEqualTo(label);
        }

        @ParameterizedTest
        @CsvSource({
            "3,1,+2 sessions,Increasing",
            "1,3,-2 sessions,Decreasing",
            "2,2,Same as last week,Stable"})
        void comparesThisWeekWithLastWeek(int thisWeek, int lastWeek, String growth, String trend) {
            List<StudySession> sessions = new ArrayList<>();
            sessions.addAll(Collections.nCopies(thisWeek, openSession(TODAY.minusDays(6).atStartOfDay())));
            sessions.addAll(Collections.nCopies(lastWeek, openSession(TODAY.minusDays(13).atStartOfDay())));
            sessions.add(openSession(TODAY.minusDays(13).atStartOfDay().minusSeconds(1)));
            when(studySessionRepository.findAll()).thenReturn(sessions);

            UserStatsDto stats = service.getUserStats();

            assertThat(stats.getUserGrowthLabel()).isEqualTo(growth);
            assertThat(stats.getSessionTrendLabel()).isEqualTo(trend);
        }

        @Test
        void countsStudentsWhoseScoresAreFalling() {
            User falling = student(1L);
            User steady = student(2L);
            usersExist(falling, steady);
            when(quizAttemptRepository.findByUserId(1L)).thenReturn(graded(falling, 90, 90, 50));
            when(quizAttemptRepository.findByUserId(2L)).thenReturn(graded(steady, 90, 90, 85));

            assertThat(service.getUserStats().getDownwardTrendStudents()).isEqualTo(1);
        }

        @ParameterizedTest
        @CsvSource({"0,5%", "80,15%", "100000,92%"})
        void storageEstimateGrowsWithTheRecordsUpToACap(long attempts, String expected) {
            when(quizAttemptRepository.count()).thenReturn(attempts);

            assertThat(service.getUserStats().getStorageCapacity()).isEqualTo(expected);
        }

        @Test
        void lastMaintenanceIsTheLastDeployment() {
            when(systemConfigRepository.findFirstBy())
                .thenReturn(Optional.of(SystemConfig.builder().lastDeployedAt(NOW).build()));

            assertThat(service.getUserStats().getLastMaintenance())
                .isEqualTo(NOW.format(DateTimeFormatter.ofPattern("MMM d, yyyy 'at' hh:mm a")));
        }
    }

    @Nested
    class Analytics {

        private DistractionEntry distraction(String reason) {
            return DistractionEntry.builder().reason(reason).build();
        }

        @Test
        void summarisesUsersAndQuizzes() {
            User one = active(student(1L));
            usersExist(one, active(student(2L)), student(3L));
            List<QuizAttempt> attempts = graded(one, 80, 65);
            attempts.add(ungraded(one));
            when(quizAttemptRepository.findAll()).thenReturn(attempts);

            AnalyticsDto analytics = service.getAnalytics(null, null);

            assertThat(analytics.getTotalUsers()).isEqualTo(3);
            assertThat(analytics.getActiveUsers()).isEqualTo(2);
            assertThat(analytics.getInactiveUsers()).isEqualTo(1);
            assertThat(analytics.getStudentCount()).isEqualTo(3);
            assertThat(analytics.getAdminCount()).isZero();
            assertThat(analytics.getActiveUserPercentage()).isEqualTo(66.7);
            assertThat(analytics.getTotalQuizzesTaken()).isEqualTo(3);
            assertThat(analytics.getAverageQuizScore()).as("ungraded attempts do not count").isEqualTo(72.5);
            assertThat(analytics.getTotalQuestions()).isEqualTo(300);
        }

        @Test
        void anEmptyPlatformHasNoDivisionByZero() {
            AnalyticsDto analytics = service.getAnalytics(null, null);

            assertThat(analytics.getActiveUserPercentage()).isZero();
            assertThat(analytics.getAverageQuizScore()).isZero();
            assertThat(analytics.getDistractionsPerHour()).isZero();
            assertThat(analytics.getFocusHistory()).hasSize(10).containsOnly(0.0);
            assertThat(analytics.getDistractionSources())
                .containsExactly(DistractionSourceDto.builder().label("No data").percentage(0).build());
        }

        @Test
        void focusHistoryIsRelativeToTheBusiestWeek() {
            sessionsExist(openSession(NOW.minusDays(1)), openSession(NOW.minusDays(2)),
                openSession(NOW.minusDays(8)), openSession(NOW.minusWeeks(11)));

            assertThat(service.getAnalytics(null, null).getFocusHistory())
                .containsExactly(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 50.0, 100.0);
        }

        @ParameterizedTest
        @CsvSource({"2,1.0,Decreasing Trend", "3,1.5,Stable Trend", "8,4.0,Increasing Trend"})
        void distractionRateIsPerStudyHour(int distractions, double rate, String trend) {
            sessionsExist(session("Physics", NOW.minusDays(1), 60), session("Physics", NOW.minusDays(2), 60));
            when(distractionRepository.findAll())
                .thenReturn(Collections.nCopies(distractions, distraction("Instagram")));

            AnalyticsDto analytics = service.getAnalytics(null, null);

            assertThat(analytics.getDistractionsPerHour()).isEqualTo(rate);
            assertThat(analytics.getDistractionTrend()).isEqualTo(trend);
        }

        @Test
        void distractionsAreGroupedByTheirCause() {
            when(distractionRepository.findAll()).thenReturn(List.of(
                distraction("Instagram"), distraction("YouTube"), distraction("Social feed"), distraction("TikTok"),
                distraction("WhatsApp"), distraction("Phone buzzed"), distraction("Group chat"),
                distraction("Snack"), distraction("Tired"),
                distraction("Daydreaming")));

            assertThat(service.getAnalytics(null, null).getDistractionSources())
                .extracting(DistractionSourceDto::getLabel, DistractionSourceDto::getPercentage)
                .containsExactly(tuple("Social Media", 40), tuple("Notifications", 30),
                    tuple("Physical Breaks", 20), tuple("Other Distractions", 10));
        }

        @Test
        void csvExportListsEveryMetric() {
            User one = active(student(1L));
            usersExist(one, admin(9L));
            when(quizAttemptRepository.findAll()).thenReturn(graded(one, 80));

            assertThat(service.exportAnalyticsCsv("2026-01-01", " ")).isEqualTo("""
                Metric,Value
                Total Users,2
                Active Users,2
                Inactive Users,0
                Students,1
                Admins,1
                Active User %,100.0%
                Total Quizzes Taken,1
                Average Quiz Score,80.0%
                Total Questions Answered,100
                Distractions Per Hour,0.0
                Date From,2026-01-01
                """);
        }
    }

    @Nested
    class AuditLogs {

        @Test
        void describesSessionsNewestFirst() {
            StudySession deepWork = session("OOP", NOW.minusHours(3), 60);
            deepWork.setDeepWork(true);
            StudySession withoutUser = session("Calculus", NOW.minusHours(4), 59);
            withoutUser.setUser(null);
            sessionsExist(withoutUser, deepWork, openSession(NOW.minusMinutes(5)),
                StudySession.builder().subject("Never started").build());

            assertThat(service.getAuditLogs())
                .extracting(AuditLogDto::getTimestamp, AuditLogDto::getUserId, AuditLogDto::getEvent,
                    AuditLogDto::getStatus)
                .containsExactly(
                    tuple("11:55:00", "u_student1", "Focus Session — Physics", "IN_PROGRESS"),
                    tuple("09:00:00", "u_student1", "Deep Work — OOP", "COMPLETED"),
                    tuple("08:00:00", "u_unknown", "Study Session — Calculus", "LOGGED"));
        }

        @Test
        void showsTheLatestFifteen() {
            when(studySessionRepository.findAll()).thenReturn(Collections.nCopies(20, openSession(NOW)));

            assertThat(service.getAuditLogs()).hasSize(15);
        }
    }

    @Nested
    class SystemIntegrity {

        private QuizAttempt attempt(String status) {
            return QuizAttempt.builder().status(status).build();
        }

        @Test
        void anIdleHealthySystemIsOperational() {
            SystemIntegrityDto integrity = service.getSystemIntegrity();

            assertThat(integrity.getIntegrityScore()).isEqualTo(92);
            assertThat(integrity.getSystemLoad()).isEqualTo(3);
            assertThat(integrity.getNodeStatus()).isEqualTo("All systems operational");
            assertThat(integrity.getQuizCompletionRate()).isEqualTo(100.0);
        }

        @Test
        void activeSessionsAreReportedAndAddLoad() {
            usersExist(active(student(1L)));
            sessionsExist(openSession(NOW), openSession(NOW), session("Physics", NOW.minusHours(2), 30));

            SystemIntegrityDto integrity = service.getSystemIntegrity();

            assertThat(integrity.getIntegrityScore()).isEqualTo(100);
            assertThat(integrity.getConcurrentSessions()).isEqualTo(2);
            assertThat(integrity.getTotalSessions()).isEqualTo(3);
            assertThat(integrity.getSystemLoad()).isEqualTo(19);
            assertThat(integrity.getNodeStatus()).isEqualTo("2 active sessions in progress");
        }

        @Test
        void systemLoadIsCapped() {
            when(studySessionRepository.findAll()).thenReturn(Collections.nCopies(50, openSession(NOW)));

            assertThat(service.getSystemIntegrity().getSystemLoad()).isEqualTo(95);
        }

        @Test
        void inactiveUsersAndAbandonedQuizzesLowerTheScore() {
            usersExist(active(student(1L)), student(2L), student(3L), student(4L));
            sessionsExist(openSession(NOW));
            when(quizAttemptRepository.findAll())
                .thenReturn(List.of(attempt("completed"), attempt("IN_PROGRESS"), attempt(null)));

            SystemIntegrityDto integrity = service.getSystemIntegrity();

            assertThat(integrity.getQuizCompletionRate()).isEqualTo(33.3);
            assertThat(integrity.getIntegrityScore()).isEqualTo(85);
            assertThat(integrity.getNodeStatus()).isEqualTo("1 active session in progress");
        }
    }

    @Nested
    class PerformanceTrends {

        private final User one = active(student(1L));
        private final User two = student(2L);

        private void attemptsExist(List<QuizAttempt> first, List<QuizAttempt> second) {
            List<QuizAttempt> all = new ArrayList<>(first);
            all.addAll(second);
            when(quizAttemptRepository.findAll()).thenReturn(all);
        }

        private QuizAttempt attemptIn(String category, String topic, int percentage, LocalDateTime startTime) {
            return QuizAttempt.builder().quiz(Quiz.builder().category(category).topic(topic).build())
                .score(percentage).totalQuestions(100).graded(true).startTime(startTime).build();
        }

        @Test
        void ranksStudentsAgainstTheAverage() {
            usersExist(one, two, admin(9L));
            attemptsExist(graded(one, 60, 80), graded(two, 90, 50));

            PerformanceTrendDto trends = service.getPerformanceTrends(null, "2026-01-01", "2026-02-01");

            assertThat(trends.getTotalStudents()).isEqualTo(2);
            assertThat(trends.getTotalQuizAttempts()).isEqualTo(4);
            assertThat(trends.getStudents())
                .extracting(StudentPerformanceDto::getId, StudentPerformanceDto::getAverageScore,
                    StudentPerformanceDto::getQuizAttempts, StudentPerformanceDto::getTrend)
                .containsExactly(tuple(1L, 70.0, 2L, "UP"), tuple(2L, 70.0, 2L, "DOWN"));
            assertThat(trends.getOverallAverageScore()).isEqualTo(70.0);
            assertThat(trends.getStudentsAboveAverage()).isZero();
        }

        @Test
        void countsStudentsAboveTheAverage() {
            usersExist(one, two);
            attemptsExist(graded(one, 90), graded(two, 40));

            PerformanceTrendDto trends = service.getPerformanceTrends("", null, null);

            assertThat(trends.getOverallAverageScore()).isEqualTo(65.0);
            assertThat(trends.getStudentsAboveAverage()).isEqualTo(1);
        }

        @ParameterizedTest
        @CsvSource({"STUDENT1,1", "student2@EXAMPLE.com,2"})
        void searchMatchesUsernameOrEmail(String search, long expectedId) {
            usersExist(one, two);

            assertThat(service.getPerformanceTrends(search, null, null).getStudents())
                .extracting(StudentPerformanceDto::getId).containsExactly(expectedId);
        }

        @Test
        void subjectsAreBrokenDownByStudyTime() {
            sessionsExist(session("Physics", NOW.minusDays(1), 60), session("Physics", NOW.minusDays(2), 30),
                session("Calculus", NOW.minusDays(1), 30));

            assertThat(service.getPerformanceTrends(null, null, null).getSubjectBreakdown())
                .extracting(SubjectPerformanceDto::getSubjectName, SubjectPerformanceDto::getAverageScore,
                    SubjectPerformanceDto::getAttempts)
                .containsExactlyInAnyOrder(tuple("Physics", 75.0, 2L), tuple("Calculus", 25.0, 1L));
        }

        @Test
        void missingStudyTimeIsShownAsNoData() {
            assertThat(service.getPerformanceTrends(null, null, null).getSubjectBreakdown())
                .extracting(SubjectPerformanceDto::getSubjectName).containsExactly("No data");
        }

        @Test
        void scoresAreAveragedPerMonthForSevenMonths() {
            List<QuizAttempt> attempts = List.of(
                attemptIn("OOP", null, 80, LocalDateTime.of(2026, 3, 1, 0, 0)),
                attemptIn("OOP", null, 60, NOW),
                attemptIn("OOP", null, 50, LocalDateTime.of(2026, 2, 28, 23, 0)),
                attemptIn("OOP", null, 90, LocalDateTime.of(2025, 9, 1, 0, 0)),
                attemptIn("OOP", null, 10, LocalDateTime.of(2025, 8, 31, 23, 0)),
                ungraded(one));
            when(quizAttemptRepository.findAll()).thenReturn(attempts);

            assertThat(service.getPerformanceTrends(null, null, null).getPerformanceOverTime())
                .extracting(MonthlyScoreDto::getMonth, MonthlyScoreDto::getScore)
                .containsExactly(tuple("Sep", 90.0), tuple("Oct", null), tuple("Nov", null), tuple("Dec", null),
                    tuple("Jan", null), tuple("Feb", 50.0), tuple("Mar", 70.0));
        }

        @Test
        void weakTopicsAreListedWorstFirst() {
            when(quizAttemptRepository.findAll()).thenReturn(List.of(
                attemptIn("OOP", "Inheritance", 50, NOW), attemptIn("OOP", "Inheritance", 60, NOW),
                attemptIn(" ", "Limits", 20, NOW),
                attemptIn(null, null, 40, NOW),
                attemptIn("Physics", null, 60, NOW),
                ungraded(one)));

            assertThat(service.getPerformanceTrends(null, null, null).getWeakTopics())
                .containsExactly("Limits", "General", "OOP");
        }

        @Test
        void studentPerformanceShowsTheLastSevenScores() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(one));
            List<QuizAttempt> attempts = graded(one, 10, 20, 30, 40, 50, 60, 70, 80);
            Collections.reverse(attempts);
            when(quizAttemptRepository.findByUserId(1L)).thenReturn(attempts);

            StudentPerformanceDto performance = service.getStudentPerformance(1L);

            assertThat(performance.getScoreHistory()).containsExactly(20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0);
            assertThat(performance.getAverageScore()).isEqualTo(45.0);
            assertThat(performance.getQuizAttempts()).isEqualTo(8);
            assertThat(performance.getStatus()).isEqualTo("Active");
        }

        @Test
        void aShortScoreHistoryIsPaddedAtTheFront() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(one));
            when(quizAttemptRepository.findByUserId(1L)).thenReturn(graded(one, 70, 80));

            assertThat(service.getStudentPerformance(1L).getScoreHistory())
                .containsExactly(0.0, 0.0, 0.0, 0.0, 0.0, 70.0, 80.0);
        }

        @ParameterizedTest
        @CsvSource({"71,UP", "70,STABLE", "50,STABLE", "49,DOWN"})
        void trendComparesTheLastScoreWithEarlierOnes(int lastScore, String trend) {
            when(userRepository.findById(1L)).thenReturn(Optional.of(one));
            when(quizAttemptRepository.findByUserId(1L)).thenReturn(graded(one, 50, 70, lastScore));

            assertThat(service.getStudentPerformance(1L).getTrend()).isEqualTo(trend);
        }

        @Test
        void aSingleAttemptHasNoTrend() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(one));
            when(quizAttemptRepository.findByUserId(1L)).thenReturn(graded(one, 10));

            assertThat(service.getStudentPerformance(1L).getTrend()).isEqualTo("STABLE");
        }

        @Test
        void studentPerformanceFailsForUnknownStudent() {
            when(userRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getStudentPerformance(1L)).hasMessage("Student not found");
        }

        @Test
        void csvExportListsStudentsAndSubjects() {
            two.setUsername("Lovelace, Ada");
            usersExist(one, two);
            attemptsExist(graded(one, 80), List.of());
            sessionsExist(session("Physics", NOW.minusDays(1), 60));

            assertThat(service.exportPerformanceCsv(null, null)).isEqualTo("""
                ID,Username,Email,Status,Avg Score (%),Quiz Attempts,Trend
                1,student1,student1@example.com,Active,80.0,1,STABLE
                2,"Lovelace, Ada",student2@example.com,,0.0,0,STABLE

                Subject,% Study Time,Sessions
                Physics,100.0,1
                """);
        }
    }

    @Test
    void platformStatsCountAllUsers() {
        when(userRepository.count()).thenReturn(12L);

        assertThat(service.getPlatformStats().getTotalUsers()).isEqualTo(12);
    }

    @Nested
    class DashboardOverview {

        private SystemAlert alertFrom(LocalDateTime time) {
            return SystemAlert.builder().title("Alert").alertType("WARNING").iconType("SYSTEM").alertTime(time).build();
        }

        @Test
        void summarisesCurrentActivity() {
            usersExist(active(student(1L)), student(2L), admin(9L));
            sessionsExist(openSession(NOW), session("Physics", NOW.minusHours(3), 60));

            AdminDashboardDto overview = service.getDashboardOverview();

            assertThat(overview.getActiveEngagement()).isEqualTo(2);
            assertThat(overview.getConcurrentSessions()).isEqualTo(1);
            assertThat(overview.getAvgFocusScore()).isEqualTo(5.0);
        }

        @Test
        void weeklyVelocityAddsUpMinutesPerDay() {
            LocalDateTime weekStart = TODAY.minusDays(6).atStartOfDay();
            sessionsExist(session("Physics", weekStart, 30), session("Physics", weekStart.plusHours(23), 15),
                session("Physics", NOW.minusHours(2), 60), session("Physics", weekStart.minusMinutes(1), 500),
                openSession(NOW));

            assertThat(service.getDashboardOverview().getWeeklyVelocity())
                .containsExactly(45L, 0L, 0L, 0L, 0L, 0L, 60L);
        }

        /** At noon UTC on Wednesday it is already Thursday in Auckland, 13 hours ahead. */
        @Test
        void weeklyVelocityUsesTheDaysOfTheAdmin() {
            adminIsIn("Pacific/Auckland");
            LocalDateTime thursday = TODAY.atTime(11, 0);
            sessionsExist(session("Physics", thursday, 60), session("Physics", thursday.minusMinutes(1), 15),
                session("Physics", thursday.minusDays(6), 30), session("Physics", thursday.minusDays(6).minusMinutes(1), 500));

            assertThat(service.getDashboardOverview().getWeeklyVelocity())
                .containsExactly(30L, 0L, 0L, 0L, 0L, 15L, 60L);
        }

        @ParameterizedTest
        @CsvSource({"0,0,0.0", "2,0,100.0", "1,2,-50.0", "4,3,33.3"})
        void engagementTrendComparesTwoWeeks(int thisWeek, int lastWeek, double trend) {
            List<StudySession> sessions = new ArrayList<>();
            sessions.addAll(Collections.nCopies(thisWeek, openSession(NOW.minusDays(1))));
            sessions.addAll(Collections.nCopies(lastWeek, openSession(NOW.minusDays(8))));
            when(studySessionRepository.findAll()).thenReturn(sessions);

            assertThat(service.getDashboardOverview().getEngagementTrend()).isEqualTo(trend);
        }

        @Test
        void peakTimesAreScaledPerWeekdayAndFourHourSlot() {
            LocalDateTime monday = TODAY.minusDays(2).atStartOfDay();
            sessionsExist(openSession(monday.plusHours(8)), openSession(monday.plusHours(11)),
                openSession(monday.plusDays(6).plusHours(23)));

            List<Integer> peaks = service.getDashboardOverview().getPeakStudyTimes();

            assertThat(peaks).hasSize(42);
            assertThat(peaks.get(2)).as("Monday 08:00-12:00").isEqualTo(4);
            assertThat(peaks.get(41)).as("Sunday 20:00-24:00").isEqualTo(2);
            assertThat(peaks.stream().filter(level -> level > 0)).hasSize(2);
        }

        @Test
        void peakTimesFollowTheClockOfEachStudent() {
            LocalDateTime sundayNight = TODAY.minusDays(3).atTime(20, 0);
            StudySession inKarachi = openSession(sundayNight);
            inKarachi.getUser().setTimeZone("Asia/Karachi");
            StudySession inNewYork = openSession(sundayNight);
            inNewYork.getUser().setTimeZone("America/New_York");
            sessionsExist(inKarachi, inNewYork);

            List<Integer> peaks = service.getDashboardOverview().getPeakStudyTimes();

            assertThat(peaks.get(0)).as("Monday 01:00 in Karachi").isEqualTo(4);
            assertThat(peaks.get(40)).as("Sunday 16:00 in New York").isEqualTo(4);
            assertThat(peaks.stream().filter(level -> level > 0)).hasSize(2);
        }

        @Test
        void alertsShowTheirAge() {
            when(systemAlertRepository.findTop10ByResolvedFalseOrderByAlertTimeDesc()).thenReturn(List.of(
                alertFrom(NOW.minusMinutes(59)), alertFrom(NOW.minusMinutes(60)), alertFrom(NOW.minusHours(24)),
                alertFrom(NOW.minusDays(2)), alertFrom(null)));

            assertThat(service.getDashboardOverview().getAlerts()).extracting(AlertSummaryDto::getTime)
                .containsExactly("59 min ago", "1 hr ago", "1 day ago", "2 days ago", "Unknown");
        }

        @Test
        void dismissRemovesTheAlert() {
            service.dismissAlert(5L);

            verify(systemAlertRepository).deleteById(5L);
        }
    }

    @Nested
    class Configuration {

        private SystemConfig existing(String cycle) {
            return SystemConfig.builder().id(1L).deepWorkMultiplier(2.0).contextSwitchPenalty(-1.0).idleDecayRate(10)
                .leaderboardResetCycle(cycle).build();
        }

        private String display(LocalDateTime time) {
            return time.format(DateTimeFormatter.ofPattern("MMM d, HH:mm"));
        }

        private LocalDateTime fourInTheMorning() {
            return TODAY.atTime(4, 0);
        }

        @Test
        void defaultsAreStoredOnFirstUse() {
            when(systemConfigRepository.findFirstBy()).thenReturn(Optional.empty());
            when(systemConfigRepository.save(any(SystemConfig.class))).then(returnsFirstArg());

            SystemConfigDto config = service.getSystemConfig();

            assertThat(config.getDeepWorkMultiplier()).isEqualTo(2.4);
            assertThat(config.getContextSwitchPenalty()).isEqualTo(-0.8);
            assertThat(config.getIdleDecayRate()).isEqualTo(25);
            assertThat(config.getLeaderboardResetCycle()).isEqualTo("BI_WEEKLY");
            assertThat(config.getNextSyncWindow()).isEqualTo(display(fourInTheMorning().plusDays(14)));
            assertThat(config.getDeployedBy()).isEqualTo("System");
        }

        @Test
        void existingConfigIsReturnedUnchanged() {
            when(systemConfigRepository.findFirstBy()).thenReturn(Optional.of(existing("WEEKLY")));

            SystemConfigDto config = service.getSystemConfig();

            assertThat(config.getDeepWorkMultiplier()).isEqualTo(2.0);
            assertThat(config.getNextSyncWindow()).isEqualTo("—");
            assertThat(config.getLastDeployedAt()).isEqualTo("—");
            verify(systemConfigRepository, never()).save(any());
        }

        @Test
        void deployStoresTheNewSettings() {
            SystemConfig stored = existing("BI_WEEKLY");
            when(systemConfigRepository.findFirstBy()).thenReturn(Optional.of(stored));
            when(systemConfigRepository.save(stored)).thenReturn(stored);

            SystemConfigDto config = service.deployConfig(new ConfigDeployRequestDto(3.0, -1.5, 40, "WEEKLY"));

            assertThat(config.getDeepWorkMultiplier()).isEqualTo(3.0);
            assertThat(config.getContextSwitchPenalty()).isEqualTo(-1.5);
            assertThat(config.getIdleDecayRate()).isEqualTo(40);
            assertThat(config.getLeaderboardResetCycle()).isEqualTo("WEEKLY");
            assertThat(config.getNextSyncWindow()).isEqualTo(display(fourInTheMorning().plusDays(7)));
            assertThat(config.getDeployedBy()).isEqualTo("Admin");
            assertThat(stored.getLastDeployedAt()).isEqualTo(NOW);
        }

        @ParameterizedTest
        @CsvSource({"9,5,500,4.0,0.0,100", "0,-9,-5,1.0,-2.0,0"})
        void deployKeepsSettingsWithinTheirLimits(double multiplier, double penalty, int decay,
                                                  double storedMultiplier, double storedPenalty, int storedDecay) {
            SystemConfig stored = existing("WEEKLY");
            when(systemConfigRepository.findFirstBy()).thenReturn(Optional.of(stored));
            when(systemConfigRepository.save(stored)).thenReturn(stored);

            SystemConfigDto config =
                service.deployConfig(new ConfigDeployRequestDto(multiplier, penalty, decay, " "));

            assertThat(config.getDeepWorkMultiplier()).isEqualTo(storedMultiplier);
            assertThat(config.getContextSwitchPenalty()).isEqualTo(storedPenalty);
            assertThat(config.getIdleDecayRate()).isEqualTo(storedDecay);
            assertThat(config.getLeaderboardResetCycle()).as("a blank cycle changes nothing").isEqualTo("WEEKLY");
        }

        @Test
        void forcedResetSchedulesTheNextCycle() {
            SystemConfig stored = existing("MONTHLY");
            when(systemConfigRepository.findFirstBy()).thenReturn(Optional.of(stored));
            when(systemConfigRepository.save(stored)).thenReturn(stored);

            service.forceLeaderboardReset();

            assertThat(stored.getNextSyncWindow()).isEqualTo(fourInTheMorning().plusMonths(1));
            assertThat(stored.getLastDeployedAt()).isEqualTo(NOW);
        }
    }

    @Nested
    class AppRules {

        private AppGovernanceRule rule(String name, String type) {
            return AppGovernanceRule.builder().id(3L).appName(name).type(type).createdAt(NOW).build();
        }

        @Test
        void listsAllRulesOrOneType() {
            when(appGovernanceRuleRepository.findAllByOrderByCreatedAtDesc())
                .thenReturn(List.of(rule("Notion", "WHITELIST"), rule("Reddit", "BLACKLIST")));
            when(appGovernanceRuleRepository.findByType("BLACKLIST")).thenReturn(List.of(rule("Reddit", "BLACKLIST")));

            assertThat(service.getAppRules(" ")).extracting(AppRuleDto::getAppName)
                .containsExactly("Notion", "Reddit");
            assertThat(service.getAppRules("blacklist")).extracting(AppRuleDto::getAppName).containsExactly("Reddit");
        }

        @Test
        void addTrimsTheNameAndNormalisesTheType() {
            when(appGovernanceRuleRepository.save(any(AppGovernanceRule.class))).then(returnsFirstArg());

            AppRuleDto added = service.addAppRule(new AddAppRuleRequestDto(" Reddit ", "blacklist"));

            assertThat(added.getAppName()).isEqualTo("Reddit");
            assertThat(added.getType()).isEqualTo("BLACKLIST");
            assertThat(service.addAppRule(new AddAppRuleRequestDto("Notion", null)).getType()).isEqualTo("WHITELIST");
        }

        @Test
        void addRejectsInvalidRules() {
            when(appGovernanceRuleRepository.existsByAppNameIgnoreCaseAndType("Reddit", "BLACKLIST")).thenReturn(true);

            assertThatThrownBy(() -> service.addAppRule(new AddAppRuleRequestDto(" ", "BLACKLIST")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("App name cannot be blank.");
            assertThatThrownBy(() -> service.addAppRule(new AddAppRuleRequestDto("Reddit", "GREYLIST")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Type must be WHITELIST or BLACKLIST.");
            assertThatThrownBy(() -> service.addAppRule(new AddAppRuleRequestDto(" Reddit", "blacklist")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("\"Reddit\" is already in the BLACKLIST.");
            verify(appGovernanceRuleRepository, never()).save(any());
        }

        @Test
        void deleteRemovesAnExistingRule() {
            when(appGovernanceRuleRepository.existsById(3L)).thenReturn(true);

            service.deleteAppRule(3L);

            verify(appGovernanceRuleRepository).deleteById(3L);
        }

        @Test
        void deleteFailsForUnknownRule() {
            when(appGovernanceRuleRepository.existsById(3L)).thenReturn(false);

            assertThatThrownBy(() -> service.deleteAppRule(3L)).hasMessage("Rule not found.");
            verify(appGovernanceRuleRepository, never()).deleteById(any());
        }

        @Test
        void csvExportListsTheRules() {
            AppGovernanceRule undated = rule("Games, all", "BLACKLIST");
            undated.setCreatedAt(null);
            when(appGovernanceRuleRepository.findAllByOrderByCreatedAtDesc())
                .thenReturn(List.of(rule("Notion", "WHITELIST"), undated));

            assertThat(service.exportAppRulesCsv()).isEqualTo("""
                ID,App Name,Type,Created At
                3,Notion,WHITELIST,2026-03-18T12:00
                3,"Games, all",BLACKLIST,
                """);
        }
    }

    @Nested
    class ModeratorStatus {

        @Test
        void showsThreeAvatarsAndCountsTheRest() {
            User inactiveAdmin = admin(5L);
            inactiveAdmin.setStatus("Inactive");
            usersExist(admin(1L), admin(2L), admin(3L), admin(4L), inactiveAdmin,
                student(6L), student(7L), student(8L));
            when(studySessionRepository.count()).thenReturn(42L);

            ModeratorStatusDto status = service.getModeratorStatus();

            assertThat(status.getModeratorCount()).isEqualTo(4);
            assertThat(status.getExtraCount()).isEqualTo(1);
            assertThat(status.getAvatars()).hasSize(3).allMatch(url -> url.contains("seed=student"));
            assertThat(status.getLiveNodes()).isEqualTo(42);
            assertThat(status.getIntegrityScore()).as("4 of 8 active, plus 20").isEqualTo(70.0);
        }

        @Test
        void integrityIsCappedAtOneHundred() {
            usersExist(admin(1L));

            ModeratorStatusDto status = service.getModeratorStatus();

            assertThat(status.getExtraCount()).isZero();
            assertThat(status.getIntegrityScore()).isEqualTo(100.0);
        }
    }
}
