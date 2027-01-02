package com.intellecta.intellecta_backend.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** What happened since the app last asked. Each event is returned once. */
public record CelebrationsResponse(
    long xpGained,
    long xp,
    int level,
    int xpProgressPct,
    List<Event> events
) {
    public enum Type { STREAK, LEVEL_UP, BADGE }

    /** Only the fields of its own type are filled in. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Event(Type type, Integer streakDays, Integer level, String levelTitle, BadgeDefinitionResponse badge) {

        public static Event streak(int days) {
            return new Event(Type.STREAK, days, null, null, null);
        }

        public static Event levelUp(int level, String title) {
            return new Event(Type.LEVEL_UP, null, level, title, null);
        }

        public static Event badge(BadgeDefinitionResponse badge) {
            return new Event(Type.BADGE, null, null, null, badge);
        }
    }
}
