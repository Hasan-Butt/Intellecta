package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.model.Achievement;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.AchievementRepository;
import com.intellecta.intellecta_backend.repository.BadgeDefinitionRepository;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GamificationServiceImplTest {

    @Mock private UserRepository userRepo;
    @Mock private StudySessionRepository sessionRepo;
    @Mock private NotesRepository notesRepo;
    @Mock private AchievementRepository achievementRepo;
    @Mock private BadgeDefinitionRepository badgeRepo;
    @Mock private BadgeDefinitionService badgeService;
    @InjectMocks private GamificationServiceImpl service;

    private final User user = student(1L);

    private BadgeDefinition badge(String ruleType, int threshold) {
        return BadgeDefinition.builder().id(3L).badgeKey("BADGE").displayName("Badge").description("Well done")
            .rarity("RARE").imageUrl("https://utfs.io/f/badge").ruleType(ruleType).ruleThreshold(threshold).build();
    }

    private StudySession session(String start, int minutes, boolean deepWork) {
        var startTime = LocalDate.of(2026, 3, 18).atTime(LocalTime.parse(start));
        return StudySession.builder().subject("Physics").startTime(startTime)
            .endTime(startTime.plusMinutes(minutes)).deepWork(deepWork).build();
    }

    private boolean isAwarded(BadgeDefinition badge, StudySession... sessions) {
        when(userRepo.findById(1L)).thenReturn(Optional.of(user));
        when(sessionRepo.findByUserIdOrderByStartTimeDesc(1L)).thenReturn(List.of(sessions));
        when(badgeRepo.findAll()).thenReturn(List.of(badge));
        return !service.checkAndAwardBadges(1L).isEmpty();
    }

    @Test
    void awardStoresTheAchievementAndReturnsTheBadge() {
        user.setStreakDays(7);
        when(userRepo.findById(1L)).thenReturn(Optional.of(user));
        when(badgeRepo.findAll()).thenReturn(List.of(badge("STREAK_DAYS", 7)));

        List<BadgeDefinitionResponse> awarded = service.checkAndAwardBadges(1L);

        ArgumentCaptor<Achievement> saved = ArgumentCaptor.forClass(Achievement.class);
        verify(achievementRepo).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getBadgeName()).isEqualTo("BADGE");
        assertThat(saved.getValue().getDescription()).isEqualTo("Well done");
        assertThat(awarded).singleElement().satisfies(b -> {
            assertThat(b.getBadgeKey()).isEqualTo("BADGE");
            assertThat(b.isEarned()).isTrue();
            assertThat(b.getImageUrl()).isEqualTo("https://utfs.io/f/badge");
        });
    }

    @Test
    void anEarnedBadgeIsNotAwardedTwice() {
        user.setStreakDays(30);
        when(achievementRepo.existsByUserIdAndBadgeName(1L, "BADGE")).thenReturn(true);

        assertThat(isAwarded(badge("STREAK_DAYS", 7))).isFalse();
        verify(achievementRepo, never()).save(any());
    }

    @Test
    void failsForUnknownUser() {
        when(userRepo.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkAndAwardBadges(1L)).hasMessage("User not found: 1");
    }

    @ParameterizedTest
    @CsvSource({"6,false", "7,true"})
    void streakRule(int streakDays, boolean expected) {
        user.setStreakDays(streakDays);

        assertThat(isAwarded(badge("STREAK_DAYS", 7))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"4,false", "5,true"})
    void totalSessionsRule(int count, boolean expected) {
        StudySession[] sessions = Collections.nCopies(count, session("10:00", 30, false)).toArray(StudySession[]::new);

        assertThat(isAwarded(badge("TOTAL_SESSIONS", 5), sessions)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"239,false", "240,true"})
    void sessionDurationRuleNeedsOneLongSession(int minutes, boolean expected) {
        assertThat(isAwarded(badge("SESSION_DURATION", 240),
            session("06:00", 200, false), session("12:00", minutes, false))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"120,true,true", "119,true,false", "120,false,false"})
    void deepWorkRuleNeedsALongDeepWorkSession(int minutes, boolean deepWork, boolean expected) {
        assertThat(isAwarded(badge("DEEP_WORK_SESSION", 120), session("10:00", minutes, deepWork)))
            .isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"07:59,true", "08:00,false"})
    void earlyBirdRuleNeedsAStartBeforeEight(String start, boolean expected) {
        assertThat(isAwarded(badge("EARLY_BIRD", 1), session(start, 30, false))).isEqualTo(expected);
    }

    @Test
    void earlyBirdRuleCountsSessionsTowardsTheThreshold() {
        assertThat(isAwarded(badge("EARLY_BIRD", 2), session("07:00", 30, false), session("09:00", 30, false)))
            .isFalse();
        assertThat(isAwarded(badge("EARLY_BIRD", 2), session("07:00", 30, false), session("06:00", 30, false)))
            .isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "22:00,30,true",
        "21:30,30,true",
        "23:30,60,true",
        "21:00,59,false",
        "14:00,60,false"})
    void nightOwlRuleNeedsAStartOrEndAfterTen(String start, int minutes, boolean expected) {
        assertThat(isAwarded(badge("NIGHT_OWL", 1), session(start, minutes, false))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"19,false", "20,true"})
    void totalNotesRule(long notes, boolean expected) {
        when(notesRepo.countByUserId(1L)).thenReturn(notes);

        assertThat(isAwarded(badge("TOTAL_NOTES", 20))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({",false", "9,false", "10,true"})
    void totalPomodorosRule(Integer pomodoros, boolean expected) {
        when(sessionRepo.sumPomodorosByUserId(1L)).thenReturn(pomodoros);

        assertThat(isAwarded(badge("TOTAL_POMODOROS", 10))).isEqualTo(expected);
    }

    @Test
    void anUnknownRuleNeverAwards() {
        user.setStreakDays(100);

        assertThat(isAwarded(badge("SOMETHING_ELSE", 1), session("10:00", 600, true))).isFalse();
    }

    @ParameterizedTest(name = "{0} at {1} UTC, in {2}: {3}")
    @CsvSource({
        "EARLY_BIRD, 02:30, Asia/Karachi, true", "EARLY_BIRD, 03:00, Asia/Karachi, false",
        "EARLY_BIRD, 07:00, Asia/Karachi, false", "NIGHT_OWL, 16:58, Asia/Karachi, false",
        "NIGHT_OWL, 17:00, Asia/Karachi, true", "NIGHT_OWL, 23:00, Asia/Karachi, true",
        "NIGHT_OWL, 23:00, America/New_York, false"})
    void timeOfDayRulesUseTheStudentsOwnClock(String rule, String start, String timeZone, boolean expected) {
        user.setTimeZone(timeZone);

        assertThat(isAwarded(badge(rule, 1), session(start, 1, false))).isEqualTo(expected);
    }
}
