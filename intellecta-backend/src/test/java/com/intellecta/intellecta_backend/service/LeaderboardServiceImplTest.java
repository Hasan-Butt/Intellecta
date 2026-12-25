package com.intellecta.intellecta_backend.service;

import java.util.HashMap;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.mockito.Spy;
import com.intellecta.intellecta_backend.dto.response.LeaderboardEntryDTO;
import com.intellecta.intellecta_backend.dto.response.PeerComparisonDTO;
import com.intellecta.intellecta_backend.enums.UserRoles;
import com.intellecta.intellecta_backend.model.SectionalXP;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.DocumentRepository;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.SectionalXPRepository;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.intellecta.intellecta_backend.service.FrozenClock.NOW;
import static com.intellecta.intellecta_backend.service.FrozenClock.TODAY;
import static com.intellecta.intellecta_backend.support.AuthTestSupport.student;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, FrozenClock.class})
class LeaderboardServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private SectionalXPRepository sectionalXPRepository;
    @Mock private StudySessionRepository sessionRepository;
    @Mock private NotesRepository notesRepository;
    @Mock private DocumentRepository documentRepository;
    @Spy private UserCalendar userCalendar = FrozenClock.calendar();
    @InjectMocks private LeaderboardServiceImpl service;

    private User studentWithXp(long id, long xp) {
        User user = student(id);
        user.setXp(xp);
        user.setAvatarUrl("avatar" + id);
        return user;
    }

    private User anonymous(User user) {
        user.setAnonymousMode(true);
        return user;
    }

    private User admin(long id, long xp) {
        User user = studentWithXp(id, xp);
        user.setRole(UserRoles.ADMIN);
        return user;
    }

    private SectionalXP sectionalXp(User user, String category, long xp) {
        return SectionalXP.builder().user(user).category(category).xp(xp).build();
    }

    private void usersExist(User... users) {
        when(userRepository.findAll()).thenReturn(List.of(users));
        for (User user : users) {
            lenient().when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        }
    }

    @Test
    void globalBoardGivesTiedUsersTheSameRankAndSkipsTheNext() {
        usersExist(studentWithXp(1, 100), studentWithXp(2, 500), studentWithXp(3, 300), studentWithXp(4, 500));

        assertThat(service.getGlobalLeaderboard(3L))
            .extracting(LeaderboardEntryDTO::getUserId, LeaderboardEntryDTO::getRank,
                LeaderboardEntryDTO::isCurrentUser)
            .containsExactly(tuple(2L, 1, false), tuple(4L, 1, false), tuple(3L, 3, true), tuple(1L, 4, false));
    }

    @Test
    void globalBoardLeavesOutAdmins() {
        usersExist(admin(9, 10_000), studentWithXp(1, 100));

        assertThat(service.getGlobalLeaderboard(1L)).singleElement().satisfies(entry -> {
            assertThat(entry.getUserId()).isEqualTo(1L);
            assertThat(entry.getRank()).isEqualTo(1);
        });
    }

    @Test
    void globalBoardShowsLevelProgressAndFocusHours() {
        usersExist(studentWithXp(1, 300), studentWithXp(2, 0));
        when(sessionRepository.totalFocusMinutesByUser()).thenReturn(List.<Object[]>of(new Object[]{1L, 95L}));

        assertThat(service.getGlobalLeaderboard(1L))
            .extracting(LeaderboardEntryDTO::getLevel, LeaderboardEntryDTO::getXpProgressPct,
                LeaderboardEntryDTO::getFocusHours)
            .containsExactly(tuple(2, 7, 2L), tuple(1, 0, 0L));
    }

    @Test
    void globalBoardMasksAnonymousUsersExceptTheRequester() {
        usersExist(anonymous(studentWithXp(1, 300)), anonymous(studentWithXp(2, 200)), studentWithXp(3, 100));

        assertThat(service.getGlobalLeaderboard(1L))
            .extracting(LeaderboardEntryDTO::getUsername, LeaderboardEntryDTO::getAvatarUrl)
            .containsExactly(tuple("student1", "avatar1"), tuple("Anonymous", null), tuple("student3", "avatar3"));
    }

    @Test
    void sectionalBoardRanksByTheCategorysXp() {
        when(sectionalXPRepository.findAll()).thenReturn(List.of(
            sectionalXp(studentWithXp(1, 300), "Physics", 40),
            sectionalXp(studentWithXp(2, 0), "physics", 90),
            sectionalXp(studentWithXp(3, 0), "Physics", 90),
            sectionalXp(studentWithXp(4, 0), "Calculus", 500),
            sectionalXp(admin(5, 0), "Physics", 900)));

        List<LeaderboardEntryDTO> board = service.getSectionalLeaderboard(1L, "PHYSICS");

        assertThat(board)
            .extracting(LeaderboardEntryDTO::getUserId, LeaderboardEntryDTO::getRank, LeaderboardEntryDTO::getXp)
            .containsExactly(tuple(2L, 1, 90L), tuple(3L, 1, 90L), tuple(1L, 3, 40L));
        assertThat(board.get(2).getLevel()).as("level comes from total XP, not sectional XP").isEqualTo(2);
        assertThat(board.get(2).isCurrentUser()).isTrue();
    }

    @Test
    void sectionalBoardMasksAnonymousUsersExceptTheRequester() {
        when(sectionalXPRepository.findAll()).thenReturn(List.of(
            sectionalXp(anonymous(studentWithXp(1, 0)), "Physics", 40),
            sectionalXp(anonymous(studentWithXp(2, 0)), "Physics", 30)));

        assertThat(service.getSectionalLeaderboard(1L, "Physics"))
            .extracting(LeaderboardEntryDTO::getUsername, LeaderboardEntryDTO::getAvatarUrl)
            .containsExactly(tuple("student1", "avatar1"), tuple("Anonymous", null));
    }

    @Test
    void categoriesAreDistinctAndSorted() {
        User user = student(1);
        when(sectionalXPRepository.findAll()).thenReturn(List.of(
            sectionalXp(user, "Physics", 1), sectionalXp(user, "Calculus", 1), sectionalXp(user, "Physics", 1),
            sectionalXp(user, " ", 1), sectionalXp(user, null, 1)));

        assertThat(service.getSectionalCategories()).containsExactly("Calculus", "Physics");
    }

    @Test
    void comparisonShowsBothStudentsStats() {
        User me = studentWithXp(1, 300);
        me.setStreakDays(4);
        usersExist(me, studentWithXp(2, 900), admin(9, 5_000));
        LocalDateTime start = NOW.minusHours(5);
        when(sessionRepository.findByUserIdOrderByStartTimeDesc(1L)).thenReturn(List.of(
            StudySession.builder().startTime(start).endTime(start.plusMinutes(100)).build(),
            StudySession.builder().startTime(start).build()));
        when(sessionRepository.countByUserId(1L)).thenReturn(2L);
        when(sessionRepository.countByUserId(2L)).thenReturn(0L);
        when(sessionRepository.sumPomodorosByUserId(1L)).thenReturn(6);
        when(sessionRepository.sumPomodorosByUserId(2L)).thenReturn(null);
        when(notesRepository.countByUserId(1L)).thenReturn(3L);
        when(notesRepository.countByUserId(2L)).thenReturn(0L);
        when(documentRepository.countByUserId(1L)).thenReturn(5L);
        when(documentRepository.countByUserId(2L)).thenReturn(0L);
        when(sectionalXPRepository.findByUserId(1L)).thenReturn(List.of(sectionalXp(me, "Physics", 40)));
        when(sectionalXPRepository.findByUserId(2L)).thenReturn(List.of());

        PeerComparisonDTO comparison = service.comparePeers(1L, 2L);

        assertThat(comparison.getMe()).satisfies(stats -> {
            assertThat(stats.getGlobalRank()).isEqualTo(2);
            assertThat(stats.getLevel()).isEqualTo(2);
            assertThat(stats.getFocusMinutes()).isEqualTo(100);
            assertThat(stats.getFocusHours()).isEqualTo(2);
            assertThat(stats.getTotalSessions()).isEqualTo(2);
            assertThat(stats.getTotalPomodoros()).isEqualTo(6);
            assertThat(stats.getStreakDays()).isEqualTo(4);
            assertThat(stats.getTotalNotes()).isEqualTo(3);
            assertThat(stats.getTotalDocuments()).isEqualTo(5);
            assertThat(stats.getSectionalXp()).isEqualTo(Map.of("Physics", 40L));
        });
        assertThat(comparison.getPeer()).satisfies(stats -> {
            assertThat(stats.getUserId()).isEqualTo(2L);
            assertThat(stats.getGlobalRank()).isEqualTo(1);
            assertThat(stats.getTotalPomodoros()).isZero();
        });
    }

    @Test
    void comparisonHeatmapScalesTheLastFourteenDays() {
        usersExist(studentWithXp(1, 0), studentWithXp(2, 0));
        long[] minutes = {90, 89, 45, 44, 15, 14, 0};
        Map<LocalDate, Long> minutesByDay = new HashMap<>();
        for (int daysAgo = 0; daysAgo < minutes.length; daysAgo++) {
            minutesByDay.put(TODAY.minusDays(daysAgo), minutes[daysAgo]);
        }
        when(sessionRepository.dailyFocusMinutes(1L, TODAY.minusDays(13), ZoneOffset.UTC)).thenReturn(minutesByDay);

        PeerComparisonDTO comparison = service.comparePeers(1L, 2L);

        assertThat(comparison.getMe().getHeatmap()).containsExactly(0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 2, 3, 3, 4);
        assertThat(comparison.getPeer().getHeatmap()).hasSize(14).containsOnly(0);
    }

    @Test
    void comparisonMasksAnAnonymousPeerButNotTheRequester() {
        usersExist(anonymous(studentWithXp(1, 0)), anonymous(studentWithXp(2, 0)));

        PeerComparisonDTO comparison = service.comparePeers(1L, 2L);

        assertThat(comparison.getMe().getUsername()).isEqualTo("student1");
        assertThat(comparison.getMe().getAvatarUrl()).isEqualTo("avatar1");
        assertThat(comparison.getPeer().getUsername()).isEqualTo("Anonymous");
        assertThat(comparison.getPeer().getAvatarUrl()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"799,Beginner", "800,Apprentice", "1853,Scholar", "3649,Expert", "6400,Master"})
    void comparisonNamesTheLevel(long xp, String title) {
        usersExist(studentWithXp(1, xp), studentWithXp(2, 0));

        assertThat(service.comparePeers(1L, 2L).getMe().getLevelTitle()).isEqualTo(title);
    }

    @Test
    void comparisonRefusesAdmins() {
        usersExist(studentWithXp(1, 0), admin(9, 0));

        assertThatThrownBy(() -> service.comparePeers(1L, 9L))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void comparisonFailsForUnknownUsers() {
        usersExist(studentWithXp(1, 0));

        assertThatThrownBy(() -> service.comparePeers(1L, 2L)).hasMessage("Peer not found: 2");
        assertThatThrownBy(() -> service.comparePeers(3L, 1L)).hasMessage("User not found: 3");
    }
}
