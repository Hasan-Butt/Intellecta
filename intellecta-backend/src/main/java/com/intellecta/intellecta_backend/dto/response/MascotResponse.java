package com.intellecta.intellecta_backend.dto.response;

/** The facts the mascot talks about. The app turns them into sentences. */
public record MascotResponse(
    String mode,
    String name,
    int streakDays,
    boolean studiedToday,
    int level,
    long xpToNextLevel,
    long reviewsDue,
    NextExam nextExam,
    WeakestSubject weakestSubject
) {
    /** Null when no exam is coming up. */
    public record NextExam(String name, long daysLeft, long topics, long topicsLeft) {}

    /** The subject with the smallest share of learned topics. Null when there are no topics. */
    public record WeakestSubject(String name, long topics, long topicsLearned) {}
}
