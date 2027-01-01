package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.request.BadgeDefinitionRequest;
import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.model.Achievement;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.repository.AchievementRepository;
import com.intellecta.intellecta_backend.repository.BadgeDefinitionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BadgeDefinitionServiceImplTest {

    @Mock private BadgeDefinitionRepository badgeRepo;
    @Mock private AchievementRepository achievementRepo;
    @Mock private UserRepository userRepo;
    @InjectMocks private BadgeDefinitionServiceImpl service;

    private BadgeDefinition badge(String key) {
        return BadgeDefinition.builder().id(1L).badgeKey(key).displayName("Marathon").description("Long session")
            .rarity("EPIC").targetPercentage(8.0).ruleType("SESSION_DURATION").ruleThreshold(240)
            .imageUrl("https://utfs.io/f/old").build();
    }

    private BadgeDefinitionRequest request(String key) {
        BadgeDefinitionRequest request = new BadgeDefinitionRequest();
        request.setBadgeKey(key);
        request.setDisplayName("Note Taker");
        return request;
    }

    @Test
    void listReportsHowManyUsersUnlockedEachBadge() {
        when(userRepo.count()).thenReturn(3L);
        when(badgeRepo.findAllByOrderByRarityAscDisplayNameAsc()).thenReturn(List.of(badge("MARATHON")));
        when(achievementRepo.countByBadgeName("MARATHON")).thenReturn(1L);

        assertThat(service.getAllBadges()).singleElement().satisfies(b -> {
            assertThat(b.getUnlockCount()).isEqualTo(1L);
            assertThat(b.getUnlockPercentage()).isEqualTo(33.3);
            assertThat(b.isEarned()).isFalse();
        });
    }

    @Test
    void unlockPercentageIsZeroWithoutUsers() {
        when(userRepo.count()).thenReturn(0L);
        when(badgeRepo.findAllByOrderByRarityAscDisplayNameAsc()).thenReturn(List.of(badge("MARATHON")));

        assertThat(service.getAllBadges()).singleElement()
            .satisfies(b -> assertThat(b.getUnlockPercentage()).isZero());
    }

    @Test
    void createNormalisesTheKeyAndFillsInDefaults() {
        when(badgeRepo.save(any(BadgeDefinition.class))).then(returnsFirstArg());

        BadgeDefinitionResponse response = service.createBadge(request("note taker"));

        assertThat(response.getBadgeKey()).isEqualTo("NOTE_TAKER");
        assertThat(response.getRarity()).isEqualTo("COMMON");
        assertThat(response.getRuleType()).isEqualTo("TOTAL_SESSIONS");
        assertThat(response.getRuleThreshold()).isEqualTo(1);
        assertThat(response.isSystemDefined()).isFalse();
    }

    @Test
    void createKeepsTheRequestedRule() {
        when(badgeRepo.save(any(BadgeDefinition.class))).then(returnsFirstArg());
        BadgeDefinitionRequest request = request("NOTE_TAKER");
        request.setRarity("RARE");
        request.setRuleType("TOTAL_NOTES");
        request.setRuleThreshold(50);

        BadgeDefinitionResponse response = service.createBadge(request);

        assertThat(response.getRarity()).isEqualTo("RARE");
        assertThat(response.getRuleType()).isEqualTo("TOTAL_NOTES");
        assertThat(response.getRuleThreshold()).isEqualTo(50);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void createRequiresAKey(String key) {
        assertThatThrownBy(() -> service.createBadge(request(key)))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("badgeKey is required");
        verify(badgeRepo, never()).save(any());
    }

    @Test
    void createRejectsAnExistingKey() {
        when(badgeRepo.existsByBadgeKey("MARATHON")).thenReturn(true);

        assertThatThrownBy(() -> service.createBadge(request("MARATHON")))
            .isInstanceOf(IllegalArgumentException.class).hasMessage("Badge key already exists: MARATHON");
        verify(badgeRepo, never()).save(any());
    }

    @Test
    void updateChangesOnlyTheProvidedFields() {
        BadgeDefinition badge = badge("MARATHON");
        when(badgeRepo.findByBadgeKey("MARATHON")).thenReturn(Optional.of(badge));
        when(badgeRepo.save(badge)).thenReturn(badge);
        BadgeDefinitionRequest request = new BadgeDefinitionRequest();
        request.setDisplayName("Ultra Marathon");
        request.setRuleThreshold(300);

        BadgeDefinitionResponse response = service.updateBadge("MARATHON", request);

        assertThat(response.getDisplayName()).isEqualTo("Ultra Marathon");
        assertThat(response.getRuleThreshold()).isEqualTo(300);
        assertThat(response.getDescription()).isEqualTo("Long session");
        assertThat(response.getRarity()).isEqualTo("EPIC");
        assertThat(response.getTargetPercentage()).isEqualTo(8.0);
        assertThat(response.getRuleType()).isEqualTo("SESSION_DURATION");
    }

    @Test
    void updateAppliesEveryField() {
        BadgeDefinition badge = badge("MARATHON");
        when(badgeRepo.findByBadgeKey("MARATHON")).thenReturn(Optional.of(badge));
        when(badgeRepo.save(badge)).thenReturn(badge);
        BadgeDefinitionRequest request = new BadgeDefinitionRequest();
        request.setDescription("New");
        request.setRarity("RARE");
        request.setTargetPercentage(20.0);
        request.setRuleType("TOTAL_NOTES");

        BadgeDefinitionResponse response = service.updateBadge("MARATHON", request);

        assertThat(response.getDescription()).isEqualTo("New");
        assertThat(response.getRarity()).isEqualTo("RARE");
        assertThat(response.getTargetPercentage()).isEqualTo(20.0);
        assertThat(response.getRuleType()).isEqualTo("TOTAL_NOTES");
        assertThat(response.getRuleThreshold()).isEqualTo(240);
    }

    @Test
    void setImageUrlReplacesTheImage() {
        BadgeDefinition badge = badge("MARATHON");
        when(badgeRepo.findByBadgeKey("MARATHON")).thenReturn(Optional.of(badge));
        when(badgeRepo.save(badge)).thenReturn(badge);

        assertThat(service.setImageUrl("MARATHON", "https://utfs.io/f/new").getImageUrl())
            .isEqualTo("https://utfs.io/f/new");
    }

    @Test
    void setImageUrlRejectsABlankUrl() {
        BadgeDefinition badge = badge("MARATHON");
        when(badgeRepo.findByBadgeKey("MARATHON")).thenReturn(Optional.of(badge));

        assertThatThrownBy(() -> service.setImageUrl("MARATHON", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(badge.getImageUrl()).isEqualTo("https://utfs.io/f/old");
    }

    @Test
    void changesFailForAnUnknownBadge() {
        when(badgeRepo.findByBadgeKey("NOPE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateBadge("NOPE", request(null))).hasMessage("Badge not found: NOPE");
        assertThatThrownBy(() -> service.setImageUrl("NOPE", "https://x")).hasMessage("Badge not found: NOPE");
        assertThatThrownBy(() -> service.deleteBadge("NOPE")).hasMessage("Badge not found: NOPE");
    }

    @Test
    void deleteRemovesACustomBadge() {
        BadgeDefinition badge = badge("NOTE_TAKER");
        when(badgeRepo.findByBadgeKey("NOTE_TAKER")).thenReturn(Optional.of(badge));

        service.deleteBadge("NOTE_TAKER");

        verify(badgeRepo).delete(badge);
    }

    @Test
    void deleteRefusesSystemBadges() {
        BadgeDefinition badge = badge("MARATHON");
        badge.setSystemDefined(true);
        when(badgeRepo.findByBadgeKey("MARATHON")).thenReturn(Optional.of(badge));

        assertThatThrownBy(() -> service.deleteBadge("MARATHON"))
            .isInstanceOf(IllegalStateException.class).hasMessage("Cannot delete system-defined badges");
        verify(badgeRepo, never()).delete(any());
    }

    @Test
    void studentListMarksWhichBadgesAreEarned() {
        LocalDateTime earnedAt = LocalDateTime.of(2026, 1, 5, 9, 0);
        when(achievementRepo.findByUserIdOrderByEarnedAtDesc(1L)).thenReturn(List.of(
            Achievement.builder().badgeName("MARATHON").earnedAt(earnedAt).build(),
            Achievement.builder().badgeName("MARATHON").earnedAt(earnedAt.minusDays(1)).build()));
        when(badgeRepo.findAllByOrderByRarityAscDisplayNameAsc())
            .thenReturn(List.of(badge("MARATHON"), badge("EARLY_BIRD")));

        List<BadgeDefinitionResponse> badges = service.getAllBadgesForStudent(1L);

        assertThat(badges).extracting(BadgeDefinitionResponse::isEarned).containsExactly(true, false);
        assertThat(badges).extracting(BadgeDefinitionResponse::getEarnedAt).containsExactly(earnedAt, null);
    }

    @Test
    void imageUrlIsNullForAnUnknownBadge() {
        when(badgeRepo.findByBadgeKey("MARATHON")).thenReturn(Optional.of(badge("MARATHON")));
        when(badgeRepo.findByBadgeKey("NOPE")).thenReturn(Optional.empty());

        assertThat(service.getImageUrl("MARATHON")).isEqualTo("https://utfs.io/f/old");
        assertThat(service.getImageUrl("NOPE")).isNull();
    }
}
