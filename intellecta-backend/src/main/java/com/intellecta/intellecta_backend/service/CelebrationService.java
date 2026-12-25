package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.dto.response.CelebrationsResponse;
import com.intellecta.intellecta_backend.dto.response.CelebrationsResponse.Event;
import com.intellecta.intellecta_backend.model.Achievement;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.model.CelebrationProgress;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.AchievementRepository;
import com.intellecta.intellecta_backend.repository.BadgeDefinitionRepository;
import com.intellecta.intellecta_backend.repository.CelebrationProgressRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.util.LevelUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Hands out streaks, level ups and badges to celebrate, each exactly once per user on whichever
 * device asks first. Works from what is stored, so it also covers progress made while the app was
 * closed, such as a quiz graded by a teacher.
 */
@Service
@RequiredArgsConstructor
public class CelebrationService {

    private final UserRepository userRepository;
    private final AchievementRepository achievementRepository;
    private final BadgeDefinitionRepository badgeRepository;
    private final CelebrationProgressRepository progressRepository;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public CelebrationsResponse claim(Long userId) {
        try {
            return transaction.execute(status -> claimNew(userId));
        } catch (DataIntegrityViolationException e) {
            // Two tabs asked for the first time at once. The other one has the answer.
            return response(user(userId), 0, List.of());
        }
    }

    private CelebrationsResponse claimNew(Long userId) {
        CelebrationProgress progress = progressRepository.findByUserId(userId).orElse(null);
        User user = user(userId);
        List<Achievement> badges = achievementRepository.findByUserIdAndCelebratedFalseOrderByEarnedAtAscIdAsc(userId);
        badges.forEach(badge -> badge.setCelebrated(true));

        if (progress == null) {
            // First visit since this feature exists: start here instead of replaying old progress.
            progressRepository.saveAndFlush(new CelebrationProgress(userId, user.getXp(), user.getLastStudyDate()));
            return response(user, 0, List.of());
        }

        List<Event> events = new ArrayList<>();
        if (isNewStreakDay(user, progress)) {
            events.add(Event.streak(user.getStreakDays()));
        }
        int level = LevelUtils.calculateLevel(user.getXp());
        if (level > LevelUtils.calculateLevel(progress.getXp())) {
            events.add(Event.levelUp(level, LevelUtils.levelTitle(level)));
        }
        for (Achievement badge : badges) {
            events.add(Event.badge(describe(badge)));
        }

        long xpGained = Math.max(0, user.getXp() - progress.getXp());
        progress.setXp(user.getXp());
        progress.setStreakDate(user.getLastStudyDate());

        return response(user, xpGained, user.isAchievementAlerts() ? events : List.of());
    }

    private boolean isNewStreakDay(User user, CelebrationProgress progress) {
        LocalDate studied = user.getLastStudyDate();
        if (studied == null || user.getStreakDays() < 1) return false;
        if (progress.getStreakDate() != null && !studied.isAfter(progress.getStreakDate())) return false;
        // After a missed day the stored streak is over, so there is nothing to celebrate.
        return !studied.isBefore(LocalDate.now(clock).minusDays(1));
    }

    private BadgeDefinitionResponse describe(Achievement achievement) {
        BadgeDefinition badge = badgeRepository.findByBadgeKey(achievement.getBadgeName()).orElse(null);
        return BadgeDefinitionResponse.builder()
            .badgeKey(achievement.getBadgeName())
            .displayName(badge != null ? badge.getDisplayName() : achievement.getBadgeName())
            .description(achievement.getDescription())
            .rarity(badge != null ? badge.getRarity() : null)
            .imageUrl(badge != null ? badge.getImageUrl() : null)
            .earned(true)
            .earnedAt(achievement.getEarnedAt())
            .build();
    }

    private CelebrationsResponse response(User user, long xpGained, List<Event> events) {
        int level = LevelUtils.calculateLevel(user.getXp());
        return new CelebrationsResponse(xpGained, user.getXp(), level, LevelUtils.xpProgressPct(user.getXp(), level), events);
    }

    private User user(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new IllegalArgumentException("User not found"));
    }
}
