package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.MascotResponse;
import com.intellecta.intellecta_backend.dto.response.MascotResponse.NextExam;
import com.intellecta.intellecta_backend.dto.response.MascotResponse.WeakestSubject;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.model.User;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import com.intellecta.intellecta_backend.repository.UserRepository;
import com.intellecta.intellecta_backend.service.UpcomingExams.UpcomingExam;
import com.intellecta.intellecta_backend.util.LevelUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Collects what the mascot can tell a student about their own progress. */
@Service
@RequiredArgsConstructor
public class MascotService {

    private final UserRepository userRepository;
    private final TopicRepository topicRepository;
    private final UpcomingExams upcomingExams;
    private final ReviewService reviewService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MascotResponse facts(Long userId) {
        LocalDate today = LocalDate.now(clock);
        User user = userRepository.findById(userId).orElseThrow(() -> new IllegalArgumentException("User not found"));
        List<Topic> topics = topicRepository.findBySubjectUserId(userId);
        int level = LevelUtils.calculateLevel(user.getXp());
        LocalDate studied = user.getLastStudyDate();
        // The stored streak is only reset when the dashboard is opened.
        boolean streakAlive = studied != null && !studied.isBefore(today.minusDays(1));
        return new MascotResponse(
            user.getMascot() == null ? "on" : user.getMascot(),
            user.getUsername(),
            streakAlive ? user.getStreakDays() : 0,
            studied != null && !studied.isBefore(today),
            level,
            LevelUtils.nextLevelXp(level) - user.getXp(),
            reviewService.countDue(userId, today),
            nextExam(userId, topics, today),
            weakestSubject(topics));
    }

    private NextExam nextExam(Long userId, List<Topic> topics, LocalDate today) {
        Map<Long, UpcomingExam> next = upcomingExams.nextBySubject(userId, today);
        UpcomingExam first = next.values().stream()
            .min(Comparator.comparing(UpcomingExam::date).thenComparing(UpcomingExam::name)).orElse(null);
        if (first == null) return null;
        List<Topic> covered = topics.stream()
            .filter(topic -> first.equals(upcomingExams.nextFor(topic, next, today))).toList();
        return new NextExam(first.name(), ChronoUnit.DAYS.between(today, first.date()),
            covered.size(), covered.size() - learned(covered));
    }

    private static WeakestSubject weakestSubject(List<Topic> topics) {
        return topics.stream().collect(Collectors.groupingBy(topic -> topic.getSubject().getId())).values().stream()
            .map(of -> new WeakestSubject(of.getFirst().getSubject().getName(), of.size(), learned(of)))
            .min(Comparator.comparingDouble((WeakestSubject s) -> (double) s.topicsLearned() / s.topics())
                .thenComparing(WeakestSubject::name))
            .orElse(null);
    }

    private static long learned(Collection<Topic> topics) {
        return topics.stream().filter(topic -> topic.getStatus().isLearned()).count();
    }
}
