package com.intellecta.intellecta_backend.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class LevelUtilsTest {

    @ParameterizedTest
    @CsvSource({"0,1", "282,1", "283,2", "519,2", "520,3", "799,3", "800,4", "6399,15", "6400,16"})
    void levelFollowsTheXpCurve(long xp, int level) {
        assertThat(LevelUtils.calculateLevel(xp)).isEqualTo(level);
    }

    @Test
    void eachLevelStartsWhereThePreviousOneEnds() {
        for (int level = 1; level < 50; level++) {
            assertThat(LevelUtils.prevLevelXp(level + 1)).isEqualTo(LevelUtils.nextLevelXp(level));
        }
        assertThat(LevelUtils.prevLevelXp(1)).isZero();
        assertThat(LevelUtils.nextLevelXp(3)).isEqualTo(800);
    }

    @ParameterizedTest
    @CsvSource({"0,1,0", "141,1,50", "800,4,0", "959,4,50", "5000,1,100"})
    void progressIsMeasuredWithinTheLevel(long xp, int level, int percent) {
        assertThat(LevelUtils.xpProgressPct(xp, level)).isEqualTo(percent);
    }
}
