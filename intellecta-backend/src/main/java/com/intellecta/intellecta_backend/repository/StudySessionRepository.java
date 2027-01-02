package com.intellecta.intellecta_backend.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.util.TimeZones;

import jakarta.persistence.LockModeType;

/**
 * Sessions are filtered and sorted by time in Java, not in the query: older ones keep their time in
 * other columns, which only {@link StudySession#getStartTime()} can turn into UTC.
 */
public interface StudySessionRepository extends JpaRepository<StudySession, Long> {

    // The time of an older session depends on its user's time zone, so load both together.
    @Override
    @EntityGraph(attributePaths = "user")
    List<StudySession> findAll();

    @EntityGraph(attributePaths = "user")
    List<StudySession> findByUserId(Long userId);

    /** Locks the session until the transaction ends, so that two requests cannot both end it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StudySession s WHERE s.id = :id")
    Optional<StudySession> findByIdForUpdate(Long id);

    long countByUserId(Long userId);

    // Total pomodoros ever completed by a user
    @Query("SELECT SUM(s.pomodorosCompleted) FROM StudySession s WHERE s.user.id = :userId")
    Integer sumPomodorosByUserId(Long userId);

    default List<StudySession> findByUserIdOrderByStartTimeDesc(Long userId) {
        return findByUserId(userId).stream()
            .sorted(Comparator.comparing(StudySession::getStartTime, Comparator.nullsLast(Comparator.reverseOrder())))
            .toList();
    }

    /** All sessions with a start and an end. */
    default List<StudySession> findAllCompletedSessions() {
        return findAll().stream().filter(StudySessionRepository::isCompleted).toList();
    }

    /** Completed sessions that started at or after the given UTC time. */
    default List<StudySession> findCompletedByUserSince(Long userId, LocalDateTime fromUtc) {
        return findByUserId(userId).stream()
            .filter(s -> isCompleted(s) && !s.getStartTime().isBefore(fromUtc))
            .toList();
    }

    // Returns Object[]{userId, totalMinutes} per user
    default List<Object[]> totalFocusMinutesByUser() {
        Map<Long, Long> minutesByUser = findAllCompletedSessions().stream()
            .collect(Collectors.groupingBy(
                s -> s.getUser().getId(),
                Collectors.summingLong(StudySession::getDurationMinutes)
            ));
        return minutesByUser.entrySet().stream()
            .map(e -> new Object[]{ e.getKey(), e.getValue() })
            .collect(Collectors.toList());
    }

    /** Focus minutes per day of the given time zone, from the given day on. */
    default Map<LocalDate, Long> dailyFocusMinutes(Long userId, LocalDate from, ZoneId zone) {
        return findCompletedByUserSince(userId, TimeZones.startOfDay(from, zone)).stream()
            .collect(Collectors.groupingBy(
                s -> TimeZones.toLocal(s.getStartTime(), zone).toLocalDate(),
                Collectors.summingLong(StudySession::getDurationMinutes)
            ));
    }

    private static boolean isCompleted(StudySession session) {
        return session.getStartTime() != null && session.getEndTime() != null;
    }
}
