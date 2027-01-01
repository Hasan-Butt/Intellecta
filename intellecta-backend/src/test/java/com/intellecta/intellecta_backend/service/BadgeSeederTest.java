package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.enums.BadgeType;
import com.intellecta.intellecta_backend.model.BadgeDefinition;
import com.intellecta.intellecta_backend.repository.BadgeDefinitionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BadgeSeederTest {

    @Mock private BadgeDefinitionRepository repo;
    @InjectMocks private BadgeSeeder seeder;

    @Test
    void seedsOneProtectedBadgePerBadgeType() {
        when(repo.existsByBadgeKey(anyString())).thenReturn(false);

        seeder.run(null);

        ArgumentCaptor<BadgeDefinition> saved = ArgumentCaptor.forClass(BadgeDefinition.class);
        verify(repo, times(BadgeType.values().length)).save(saved.capture());
        List<BadgeDefinition> badges = saved.getAllValues();
        assertThat(badges).extracting(BadgeDefinition::getBadgeKey)
            .containsExactlyInAnyOrderElementsOf(Arrays.stream(BadgeType.values()).map(Enum::name).toList());
        assertThat(badges).allSatisfy(badge -> {
            assertThat(badge.isSystemDefined()).isTrue();
            assertThat(badge.getRuleThreshold()).isPositive();
            assertThat(badge.getRuleType()).isNotBlank();
        });
    }

    @Test
    void addsOnlyTheMissingBadges() {
        when(repo.existsByBadgeKey(anyString())).thenAnswer(call -> !"MARATHON".equals(call.getArgument(0)));

        seeder.run(null);

        ArgumentCaptor<BadgeDefinition> saved = ArgumentCaptor.forClass(BadgeDefinition.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getBadgeKey()).isEqualTo("MARATHON");
        assertThat(saved.getValue().getRuleType()).isEqualTo("SESSION_DURATION");
        assertThat(saved.getValue().getRuleThreshold()).isEqualTo(240);
    }

    @Test
    void leavesExistingBadgesUntouched() {
        when(repo.existsByBadgeKey(anyString())).thenReturn(true);

        seeder.run(null);

        verify(repo, never()).save(any());
    }
}
