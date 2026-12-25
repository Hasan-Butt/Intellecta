package com.intellecta.intellecta_backend.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.intellecta.intellecta_backend.dto.request.StudySessionRequest;
import com.intellecta.intellecta_backend.dto.response.BadgeDefinitionResponse;
import com.intellecta.intellecta_backend.dto.response.StudySessionResponse;
import com.intellecta.intellecta_backend.model.StudySession;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.StudySessionRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import com.intellecta.intellecta_backend.security.SecurityUtils;

@Service
@RequiredArgsConstructor
public class StudySessionServiceImpl implements StudySessionService {

    private final StudySessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final GamificationService gamificationService;
    private final TransactionOperations transaction;
    private final UserCalendar userCalendar;
    private final Clock clock;

    @Override
    public StudySessionResponse startSession(Long userId, StudySessionRequest req) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("User not found"));

        StudySession session = StudySession.builder()
            .user(user)
            .subject(req.getSubject())
            .startTime(LocalDateTime.now(clock))
            .deepWork(req.isDeepWork())
            .pomodorosCompleted(0)
            .build();

        return toResponse(sessionRepository.save(session));
    }

    @Override
    public StudySessionResponse endSession(Long sessionId, StudySessionRequest request) {
        Ended ended = transaction.execute(status -> endOnce(sessionId, request));

        // Check & award badges after session ends
        List<BadgeDefinitionResponse> newBadges = new java.util.ArrayList<>();
        if (ended.justNow()) {
            try {
                newBadges = gamificationService.checkAndAwardBadges(ended.session().getUser().getId());
            } catch (Exception e) {
                // Non-fatal — badge check failure should not break session end
            }
        }

        StudySessionResponse res = toResponse(ended.session());
        res.setNewBadges(newBadges);
        return res;
    }

    private record Ended(StudySession session, boolean justNow) {}

    private Ended endOnce(Long sessionId, StudySessionRequest request) {
        StudySession session = sessionRepository.findByIdForUpdate(sessionId)
            .orElseThrow(() -> new RuntimeException("Session not found"));
        SecurityUtils.validateUser(session.getUser().getId());
        if (session.getEndTime() != null) {
            // A double click, or a retry after a lost answer. The XP was awarded the first time.
            return new Ended(session, false);
        }

        session.setEndTime(LocalDateTime.now(clock));
        if (request != null) {
            session.setPomodorosCompleted(request.getPomodorosCompleted());
            award(session.getUser(), xpEarned(session));
        }
        return new Ended(sessionRepository.save(session), true);
    }

    /** 50 XP per completed pomodoro, or 2 XP per minute when none was completed. */
    private static long xpEarned(StudySession session) {
        int pomodoros = session.getPomodorosCompleted();
        return pomodoros > 0 ? pomodoros * 50L : session.getDurationMinutes() * 2;
    }

    private void award(User user, long xp) {
        if (xp <= 0) return;
        user.setXp(user.getXp() + xp);

        // ── Streak Logic ──
        LocalDate today = userCalendar.today(user);
        LocalDate lastStudy = user.getLastStudyDate();
        if (lastStudy == null) {
            user.setStreakDays(1);
            user.setLastStudyDate(today);
        } else if (lastStudy.isBefore(today)) {
            boolean consecutive = lastStudy.plusDays(1).equals(today);
            user.setStreakDays(consecutive ? user.getStreakDays() + 1 : 1);
            user.setLastStudyDate(today);
        }
        // If lastStudy is today, do nothing (streak already counted)

        userRepository.save(user);
    }

    @Override
    public List<StudySessionResponse> getUserSessions(Long userId) {
        return sessionRepository.findByUserIdOrderByStartTimeDesc(userId)
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    private StudySessionResponse toResponse(StudySession s) {
        return StudySessionResponse.builder()
            .id(s.getId())
            .subject(s.getSubject())
            .startTime(s.getStartTime())
            .endTime(s.getEndTime())
            .pomodorosCompleted(s.getPomodorosCompleted())
            .deepWork(s.isDeepWork())
            .durationMinutes(s.getDurationMinutes())
            .xpEarned(xpEarned(s))
            .build();
    }
}