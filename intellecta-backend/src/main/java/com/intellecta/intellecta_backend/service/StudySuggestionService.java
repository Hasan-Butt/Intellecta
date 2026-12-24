package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.StudySuggestionResponse;
import com.intellecta.intellecta_backend.dto.response.StudySuggestionResponse.SuggestedTopic;
import com.intellecta.intellecta_backend.enums.TopicStatus;
import com.intellecta.intellecta_backend.model.Course;
import com.intellecta.intellecta_backend.model.Exam;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.repository.CourseRepository;
import com.intellecta.intellecta_backend.repository.ExamRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Picks the topic that needs attention most: how much is left to learn, or how overdue its
 * review is, multiplied by how close its exam is.
 */
@Service
@RequiredArgsConstructor
public class StudySuggestionService {

    private static final double NOT_STARTED = 100;
    private static final double IN_PROGRESS = 75;
    private static final double REVIEW_DUE = 60;
    private static final double PER_OVERDUE_DAY = 10;
    private static final int MAX_OVERDUE_DAYS = 6;

    private final TopicRepository topicRepository;
    private final ExamRepository examRepository;
    private final CourseRepository courseRepository;
    private final Clock clock;

    private record UpcomingExam(String name, LocalDate date) {}

    private record Candidate(Topic topic, UpcomingExam exam, double score) {}

    @Transactional(readOnly = true)
    public StudySuggestionResponse suggest(Long userId) {
        LocalDate today = LocalDate.now(clock);
        List<Topic> topics = topicRepository.findBySubjectUserId(userId);
        if (topics.isEmpty()) {
            return new StudySuggestionResponse(null, "Add topics in the coverage tracker to get a suggestion.");
        }
        Map<Long, UpcomingExam> nextExams = nextExamBySubject(userId, today);
        return topics.stream()
            .filter(topic -> !topic.getStatus().isLearned() || isReviewDue(topic, today))
            .map(topic -> {
                UpcomingExam exam = examFor(topic, nextExams, today);
                return new Candidate(topic, exam, need(topic, today) * urgency(exam, today));
            })
            .max(Comparator.comparingDouble(Candidate::score)
                .thenComparing(candidate -> candidate.topic().getId(), Comparator.reverseOrder()))
            .map(best -> new StudySuggestionResponse(toSuggestion(best, today), null))
            .orElseGet(() -> new StudySuggestionResponse(null,
                "You have learned every topic and no topic review is due. Enjoy the break!"));
    }

    private static double need(Topic topic, LocalDate today) {
        if (topic.getStatus() == TopicStatus.NOT_STARTED) return NOT_STARTED;
        if (topic.getStatus() == TopicStatus.IN_PROGRESS) return IN_PROGRESS;
        return REVIEW_DUE + PER_OVERDUE_DAY * Math.min(MAX_OVERDUE_DAYS, overdueDays(topic, today));
    }

    /** 1 without an exam, about 2 two weeks before it, 4.5 three days before it and 15 on the day. */
    private static double urgency(UpcomingExam exam, LocalDate today) {
        return exam == null ? 1 : 1 + 14.0 / (ChronoUnit.DAYS.between(today, exam.date()) + 1);
    }

    private static boolean isReviewDue(Topic topic, LocalDate today) {
        return topic.getReview() != null && !topic.getReview().getDueOn().isAfter(today);
    }

    private static long overdueDays(Topic topic, LocalDate today) {
        return ChronoUnit.DAYS.between(topic.getReview().getDueOn(), today);
    }

    /** A topic linked to an exam counts towards that exam; any other topic counts towards the subject's next one. */
    private static UpcomingExam examFor(Topic topic, Map<Long, UpcomingExam> nextExams, LocalDate today) {
        Exam own = topic.getExam();
        if (own == null) return nextExams.get(topic.getSubject().getId());
        return own.getExamDate().isBefore(today) ? null : toUpcoming(own);
    }

    private static UpcomingExam toUpcoming(Exam exam) {
        return new UpcomingExam(exam.getSubject().getName() + " " + exam.getName(), exam.getExamDate());
    }

    private Map<Long, UpcomingExam> nextExamBySubject(Long userId, LocalDate today) {
        Map<Long, UpcomingExam> next = new HashMap<>();
        for (Exam exam : examRepository.findBySubjectUserIdAndExamDateGreaterThanEqual(userId, today)) {
            next.merge(exam.getSubject().getId(), toUpcoming(exam), StudySuggestionService::earlier);
        }
        for (Course course : courseRepository.findByUserIdOrderByExamDateAsc(userId)) {
            LocalDate date = course.getExamDate();
            if (course.getSubject() == null || date == null || date.isBefore(today)) continue;
            next.merge(course.getSubject().getId(), new UpcomingExam(course.getCourseName() + " exam", date),
                StudySuggestionService::earlier);
        }
        return next;
    }

    private static UpcomingExam earlier(UpcomingExam a, UpcomingExam b) {
        return b.date().isBefore(a.date()) ? b : a;
    }

    /** Every reason is a factor of the score, so the student sees why this topic won. */
    private static SuggestedTopic toSuggestion(Candidate best, LocalDate today) {
        Topic topic = best.topic();
        boolean review = topic.getStatus().isLearned();
        List<String> reasons = new ArrayList<>();
        if (best.exam() != null) {
            reasons.add(best.exam().name() + " is " + when(ChronoUnit.DAYS.between(today, best.exam().date())) + ".");
        }
        if (review) {
            long overdue = overdueDays(topic, today);
            reasons.add(overdue == 0 ? "Its review is due today." : "Its review is " + days(overdue) + " overdue.");
        } else {
            reasons.add(topic.getStatus() == TopicStatus.NOT_STARTED
                ? "You have not started this topic yet." : "You have started this topic but not finished it.");
        }
        return new SuggestedTopic(topic.getId(), topic.getTitle(), topic.getSubject().getName(), review, reasons);
    }

    private static String when(long days) {
        return days == 0 ? "today" : days == 1 ? "tomorrow" : "in " + days(days);
    }

    private static String days(long count) {
        return count + (count == 1 ? " day" : " days");
    }
}
