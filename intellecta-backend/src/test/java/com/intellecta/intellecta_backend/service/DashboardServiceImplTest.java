package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.DashboardResponse;
import com.intellecta.intellecta_backend.dto.response.DashboardResponse.BadgeDTO;
import com.intellecta.intellecta_backend.dto.response.DashboardResponse.SubjectFocusDTO;
import com.intellecta.intellecta_backend.dto.response.FocusDayDTO;
import com.intellecta.intellecta_backend.dto.response.LeaderboardEntryDTO;
import com.intellecta.intellecta_backend.dto.response.ReviewItemDTO;
import com.intellecta.intellecta_backend.dto.response.ScheduleBlockDTO;
import com.intellecta.intellecta_backend.model.Achievement;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.DistractionEntry;
import com.intellecta.intellecta_backend.model.Notes;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.AchievementRepository;
import com.intellecta.intellecta_backend.repository.BadgeDefinitionRepository;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.DistractionRepository;
import com.intellecta.intellecta_backend.repository.DocumentRepository;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.SubjectRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.service.FrozenClock.NOW;
import static com.intellecta.intellecta_backend.service.FrozenClock.TODAY;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, FrozenClock.class})
class DashboardServiceImplTest {

    private static final LocalDateTime WEEK_START = TODAY.minusDays(6).atStartOfDay();

    @Mock private UserRepository userRepository;
    @Mock private StudySessionRepository sessionRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private NotesRepository notesRepository;
    @Mock private DocumentRepository documentRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private AchievementRepository achievementRepository;
    @Mock private DistractionRepository distractionRepository;
    @Mock private GamificationService gamificationService;
    @Mock private BadgeDefinitionRepository badgeDefinitionRepository;
    @InjectMocks private DashboardServiceImpl service;

    private final User user = student(1L);

    private DashboardResponse dashboard() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        return service.getDashboard(1L);
    }

    private User studentWithXp(long id, long xp) {
        User student = student(id);
        student.setXp(xp);
        return student;
    }

    private StudySession session(String subject, int minutes) {
        return StudySession.builder().subject(subject).startTime(NOW.minusHours(10))
            .endTime(NOW.minusHours(10).plusMinutes(minutes)).build();
    }

    private Course examOn(LocalDate date) {
        return Course.builder().id(4L).courseName("Calculus").examDate(date).build();
    }

    private void leaderboardHas(User... users) {
        when(userRepository.findAll()).thenReturn(new ArrayList<>(List.of(users)));
    }

    @Test
    void failsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDashboard(1L)).hasMessage("User not found: 1");
    }

    @Test
    void aNewUserGetsAnEmptyDashboard() {
        when(sessionRepository.sumPomodorosByUserId(1L)).thenReturn(null);

        DashboardResponse dashboard = dashboard();

        assertThat(dashboard.getTodayStudyHours()).isZero();
        assertThat(dashboard.getDailyGoalPct()).isZero();
        assertThat(dashboard.getTotalPomodoros()).isZero();
        assertThat(dashboard.getLevel()).isEqualTo(1);
        assertThat(dashboard.getLevelTitle()).isEqualTo("Beginner");
        assertThat(dashboard.getRecentBadges()).isEmpty();
        assertThat(dashboard.getSubjectFocus()).isEmpty();
        assertThat(dashboard.getTodaySchedule()).isEmpty();
        assertThat(dashboard.getFocusWeek()).hasSize(7).allMatch(day -> day.getFocusMinutes() == 0);
        assertThat(dashboard.getDistractionSummary().getMostRecentReason()).isEqualTo("None logged");
        assertThat(dashboard.getDistractionSummary().getDailyCounts()).containsExactly(0L, 0L, 0L, 0L, 0L, 0L, 0L);
    }

    @Test
    void openingTheDashboardAwardsPendingBadges() {
        dashboard();

        verify(gamificationService).checkAndAwardBadges(1L);
    }

    @Test
    void countsComeFromTheirRepositories() {
        when(notesRepository.countByUserId(1L)).thenReturn(4L);
        when(notesRepository.countByUserIdAndFlaggedForReviewTrue(1L)).thenReturn(2L);
        when(documentRepository.countByUserId(1L)).thenReturn(5L);
        when(subjectRepository.countByUserId(1L)).thenReturn(3L);
        when(sessionRepository.sumPomodorosByUserId(1L)).thenReturn(9);
        when(sessionRepository.findByUserIdOrderByStartTimeDesc(1L))
            .thenReturn(List.of(session("Physics", 30), session("Physics", 30)));

        DashboardResponse dashboard = dashboard();

        assertThat(dashboard.getTotalNotes()).isEqualTo(4);
        assertThat(dashboard.getReviewQueueCount()).isEqualTo(2);
        assertThat(dashboard.getTotalDocuments()).isEqualTo(5);
        assertThat(dashboard.getTotalSubjects()).isEqualTo(3);
        assertThat(dashboard.getTotalPomodoros()).isEqualTo(9);
        assertThat(dashboard.getTotalSessions()).isEqualTo(2);
    }

    @Test
    void usernameIsCapitalised() {
        assertThat(dashboard().getUsername()).isEqualTo("Student1");

        user.setUsername(null);
        assertThat(dashboard().getUsername()).isEmpty();
    }

    @Test
    void aStreakIsResetAfterAMissedDay() {
        user.setStreakDays(5);
        user.setLastStudyDate(TODAY.minusDays(2));

        assertThat(dashboard().getStreakDays()).isZero();
        assertThat(user.getStreakDays()).isZero();
        verify(userRepository).save(user);
    }

    @ParameterizedTest
    @CsvSource({"0", "1"})
    void aStreakSurvivesUntilTheEndOfTheNextDay(int daysSinceLastStudy) {
        user.setStreakDays(5);
        user.setLastStudyDate(TODAY.minusDays(daysSinceLastStudy));

        assertThat(dashboard().getStreakDays()).isEqualTo(5);
        verify(userRepository, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"90,3,1.5,50", "240,3,4.0,100", "20,6,0.3,5"})
    void dailyGoalTracksTodaysSessions(int minutes, double goal, double hours, int percent) {
        user.setDailyGoalHours(goal);
        when(sessionRepository.findByUserIdAndStartTimeAfter(1L, TODAY.atStartOfDay()))
            .thenReturn(List.of(session("Physics", minutes - 10), session("Calculus", 10)));

        DashboardResponse dashboard = dashboard();

        assertThat(dashboard.getTodayStudyHours()).isEqualTo(hours);
        assertThat(dashboard.getDailyGoalHours()).isEqualTo(goal);
        assertThat(dashboard.getDailyGoalPct()).isEqualTo(percent);
    }

    @Test
    void dailyGoalFallsBackToSixHours() {
        user.setDailyGoalHours(0);

        assertThat(dashboard().getDailyGoalHours()).isEqualTo(6.0);
    }

    @ParameterizedTest
    @CsvSource({"799,3,Beginner", "800,4,Apprentice", "1853,7,Scholar", "3649,11,Expert", "6400,16,Master"})
    void xpDeterminesLevelAndTitle(long xp, int level, String title) {
        user.setXp(xp);

        DashboardResponse dashboard = dashboard();

        assertThat(dashboard.getCurrentXp()).isEqualTo(xp);
        assertThat(dashboard.getLevel()).isEqualTo(level);
        assertThat(dashboard.getLevelTitle()).isEqualTo(title);
        assertThat(dashboard.getNextLevelXp()).isGreaterThan(xp);
    }

    @Test
    void recentBadgesCarryTheirImages() {
        when(achievementRepository.findTop3ByUserIdOrderByEarnedAtDesc(1L)).thenReturn(List.of(
            Achievement.builder().badgeName("MARATHON").build(), Achievement.builder().badgeName("REMOVED").build()));
        when(badgeDefinitionRepository.findByBadgeKey("MARATHON"))
            .thenReturn(Optional.of(BadgeDefinition.builder().imageUrl("https://utfs.io/f/marathon").build()));
        when(badgeDefinitionRepository.findByBadgeKey("REMOVED")).thenReturn(Optional.empty());

        assertThat(dashboard().getRecentBadges()).extracting(BadgeDTO::getKey, BadgeDTO::getImageUrl)
            .containsExactly(tuple("MARATHON", "https://utfs.io/f/marathon"), tuple("REMOVED", null));
    }

    @Test
    void focusWeekCoversTheLastSevenDays() {
        when(sessionRepository.dailyFocusMinutes(1L, WEEK_START)).thenReturn(List.of(
            new Object[]{java.sql.Date.valueOf(TODAY.minusDays(6)), 45L},
            new Object[]{TODAY, 120L}));
        when(distractionRepository.findByUserIdAndLoggedAtAfterOrderByLoggedAtDesc(1L, WEEK_START))
            .thenReturn(List.of(DistractionEntry.builder().loggedAt(NOW.minusDays(1)).build()));

        assertThat(dashboard().getFocusWeek())
            .extracting(FocusDayDTO::getDayLabel, FocusDayDTO::getFocusMinutes, FocusDayDTO::isHadDistraction)
            .containsExactly(tuple("Thu", 45L, false), tuple("Fri", 0L, false), tuple("Sat", 0L, false),
                tuple("Sun", 0L, false), tuple("Mon", 0L, false), tuple("Tue", 0L, true), tuple("Wed", 120L, false));
    }

    @Test
    void scheduleCountsDownToUpcomingExams() {
        when(courseRepository.findByUserIdAndExamDateAfterOrderByExamDateAsc(eq(1L), any())).thenReturn(List.of(
            examOn(TODAY.plusDays(1)), examOn(TODAY.plusDays(3)), examOn(TODAY.plusDays(4))));

        assertThat(dashboard().getTodaySchedule())
            .extracting(ScheduleBlockDTO::getSubject, ScheduleBlockDTO::getTopic, ScheduleBlockDTO::getBadge,
                ScheduleBlockDTO::getDuration)
            .containsExactly(
                tuple("Calculus", "Exam in 1 day", "Urgent", null),
                tuple("Calculus", "Exam in 3 days", "Urgent", null),
                tuple("Calculus", "Exam in 4 days", null, TODAY.plusDays(4).toString()));
    }

    @Test
    void reviewQueueMarksNotesUntouchedForTwoDaysAsUrgent() {
        when(notesRepository.findByUserIdAndFlaggedForReviewTrue(1L)).thenReturn(List.of(
            Notes.builder().id(1L).title("Fresh").content("Body").updatedAt(NOW.minusMinutes(59)).build(),
            Notes.builder().id(2L).title("Yesterday").updatedAt(NOW.minusHours(47)).build(),
            Notes.builder().id(3L).title("Old").updatedAt(NOW.minusHours(48)).build(),
            Notes.builder().id(4L).title("Hours").updatedAt(NOW.minusMinutes(60)).build()));

        List<ReviewItemDTO> queue = dashboard().getReviewQueue();

        assertThat(queue)
            .extracting(ReviewItemDTO::getTitle, ReviewItemDTO::getSubtitle, ReviewItemDTO::isUrgent)
            .containsExactly(tuple("Fresh", "59m ago", false), tuple("Yesterday", "1d ago", false),
                tuple("Old", "2d ago", true), tuple("Hours", "1h ago", false));
        assertThat(queue.getFirst().getContent()).isEqualTo("Body");
    }

    @Test
    void reviewQueueShowsAtMostFiveNotes() {
        when(notesRepository.findByUserIdAndFlaggedForReviewTrue(1L))
            .thenReturn(Collections.nCopies(8, Notes.builder().title("Note").updatedAt(NOW).build()));

        assertThat(dashboard().getReviewQueue()).hasSize(5);
    }

    @Test
    void distractionSummaryShowsTheLatestAndDailyCounts() {
        when(distractionRepository.findTopByUserIdOrderByLoggedAtDesc(1L)).thenReturn(
            DistractionEntry.builder().reason("Instagram").loggedAt(NOW.minusMinutes(17)).build());
        when(distractionRepository.dailyDistractionCounts(1L, WEEK_START)).thenReturn(List.of(
            new Object[]{java.sql.Date.valueOf(TODAY.minusDays(2)), 3L},
            new Object[]{TODAY, 1L}));

        assertThat(dashboard().getDistractionSummary()).satisfies(summary -> {
            assertThat(summary.getMostRecentReason()).isEqualTo("Instagram");
            assertThat(summary.getMostRecentTimeAgo()).isEqualTo("17m ago");
            assertThat(summary.getDailyCounts()).containsExactly(0L, 0L, 0L, 0L, 3L, 0L, 1L);
        });
    }

    @Test
    void leaderboardGivesTiedUsersTheSameRank() {
        leaderboardHas(studentWithXp(1, 100), studentWithXp(2, 500), studentWithXp(3, 500));

        DashboardResponse dashboard = dashboard();

        assertThat(dashboard.getLeaderboard())
            .extracting(LeaderboardEntryDTO::getUserId, LeaderboardEntryDTO::getRank,
                LeaderboardEntryDTO::isCurrentUser)
            .containsExactly(tuple(2L, 1, false), tuple(3L, 1, false), tuple(1L, 3, true));
        assertThat(dashboard.getCurrentUserRank()).isEqualTo(3);
    }

    @Test
    void leaderboardShowsFiveUsersButRanksEveryone() {
        leaderboardHas(studentWithXp(1, 10), studentWithXp(2, 20), studentWithXp(3, 30), studentWithXp(4, 40),
            studentWithXp(5, 50), studentWithXp(6, 60), studentWithXp(7, 70));

        DashboardResponse dashboard = dashboard();

        assertThat(dashboard.getLeaderboard()).extracting(LeaderboardEntryDTO::getUserId)
            .containsExactly(7L, 6L, 5L, 4L, 3L);
        assertThat(dashboard.getCurrentUserRank()).isEqualTo(7);
    }

    @Test
    void subjectFocusSharesOutTheStudyTime() {
        StudySession unfinished = StudySession.builder().subject("History").startTime(NOW.minusHours(1)).build();
        when(sessionRepository.findByUserIdOrderByStartTimeDesc(1L)).thenReturn(List.of(
            session("Calculus", 60), session("Physics", 90), session("Physics", 90), unfinished));

        assertThat(dashboard().getSubjectFocus())
            .extracting(SubjectFocusDTO::getSubject, SubjectFocusDTO::getHours, SubjectFocusDTO::getPercentage)
            .containsExactly(tuple("Physics", 3.0, 75), tuple("Calculus", 1.0, 25));
    }

    @Test
    void subjectFocusShowsTheFiveBiggestSubjects() {
        when(sessionRepository.findByUserIdOrderByStartTimeDesc(1L)).thenReturn(List.of(
            session("A", 10), session("B", 20), session("C", 30), session("D", 40), session("E", 50),
            session("F", 60)));

        assertThat(dashboard().getSubjectFocus()).extracting(SubjectFocusDTO::getSubject)
            .containsExactly("F", "E", "D", "C", "B");
    }

    @Test
    void subjectFocusIsEmptyWhileNothingIsFinished() {
        when(sessionRepository.findByUserIdOrderByStartTimeDesc(1L))
            .thenReturn(List.of(StudySession.builder().subject("Physics").startTime(NOW).build()));

        assertThat(dashboard().getSubjectFocus()).isEmpty();
    }

    @Test
    void updateDailyGoalSavesTheNewGoal() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        service.updateDailyGoal(1L, 4.5);

        assertThat(user.getDailyGoalHours()).isEqualTo(4.5);
        verify(userRepository).save(user);
    }

    @Test
    void updateDailyGoalFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateDailyGoal(1L, 4)).hasMessage("User not found: 1");
    }
}
