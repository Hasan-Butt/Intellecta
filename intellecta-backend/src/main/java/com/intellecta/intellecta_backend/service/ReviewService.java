package com.intellecta.intellecta_backend.service;

import com.intellecta.intellecta_backend.dto.response.ReviewItemDTO;
import com.intellecta.intellecta_backend.dto.response.ReviewQueueResponse;
import com.intellecta.intellecta_backend.dto.response.ReviewResultResponse;
import com.intellecta.intellecta_backend.enums.ReviewItemType;
import com.intellecta.intellecta_backend.model.Notes;
import com.intellecta.intellecta_backend.model.ReviewSchedule;
import com.intellecta.intellecta_backend.model.Topic;
import com.intellecta.intellecta_backend.repository.NotesRepository;
import com.intellecta.intellecta_backend.repository.TopicRepository;
import com.intellecta.intellecta_backend.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** One queue for the two things a student reviews: flagged notes and learned coverage topics. */
@Service
@RequiredArgsConstructor
public class ReviewService {

    private static final long URGENT_AFTER_DAYS = 2;

    private final NotesRepository notesRepository;
    private final TopicRepository topicRepository;
    private final UserCalendar userCalendar;

    @Transactional(readOnly = true)
    public ReviewQueueResponse getQueue(Long userId) {
        LocalDate today = userCalendar.today(userId);
        List<ReviewItemDTO> planned = Stream.concat(
                notesRepository.findByUserIdAndFlaggedForReviewTrue(userId).stream().map(n -> toItem(n, today)),
                topicRepository.findBySubjectUserIdAndReviewDueOnIsNotNull(userId).stream().map(t -> toItem(t, today)))
            .sorted(Comparator.comparing(ReviewItemDTO::getDueOn))
            .toList();
        return new ReviewQueueResponse(
            planned.stream().filter(item -> !item.getDueOn().isAfter(today)).toList(),
            planned.stream().map(ReviewItemDTO::getDueOn).filter(due -> due.isAfter(today)).findFirst().orElse(null));
    }

    @Transactional(readOnly = true)
    public long countDue(Long userId, LocalDate day) {
        return notesRepository.findByUserIdAndFlaggedForReviewTrue(userId).stream().filter(n -> isDue(n.getReview(), day)).count()
            + topicRepository.findBySubjectUserIdAndReviewDueOnIsNotNull(userId).stream().filter(t -> isDue(t.getReview(), day)).count();
    }

    /** Answering an item that is not due changes nothing, so a repeated request cannot skip an interval. */
    @Transactional
    public ReviewResultResponse record(ReviewItemType type, Long id, boolean remembered) {
        ReviewSchedule schedule = switch (type) {
            case NOTE -> {
                Notes note = notesRepository.findById(id).orElseThrow(ReviewService::gone);
                SecurityUtils.validateUser(note.getUser().getId());
                LocalDate today = userCalendar.today(note.getUser());
                if (note.isFlaggedForReview() && isDue(note.getReview(), today)) {
                    note.setReview(answer(note.getReview(), remembered, today));
                    note.setFlaggedForReview(note.getReview() != null);
                }
                yield note.getReview();
            }
            case TOPIC -> {
                Topic topic = topicRepository.findById(id).orElseThrow(ReviewService::gone);
                SecurityUtils.validateUser(topic.getSubject().getUser().getId());
                LocalDate today = userCalendar.today(topic.getSubject().getUser());
                if (topic.getReview() != null && isDue(topic.getReview(), today)) {
                    topic.setReview(answer(topic.getReview(), remembered, today));
                }
                yield topic.getReview();
            }
        };
        return new ReviewResultResponse(schedule == null ? null : schedule.getDueOn());
    }

    private static ReviewSchedule answer(ReviewSchedule current, boolean remembered, LocalDate today) {
        return remembered ? ReviewSchedule.next(current, today) : ReviewSchedule.start(today);
    }

    /** A flagged note without a schedule has not been reviewed yet, so it is due at once. */
    private static boolean isDue(ReviewSchedule schedule, LocalDate today) {
        return schedule == null || !schedule.getDueOn().isAfter(today);
    }

    private static IllegalArgumentException gone() {
        return new IllegalArgumentException("That item is no longer in your review queue.");
    }

    private static ReviewItemDTO toItem(Notes note, LocalDate today) {
        LocalDate dueOn = today;
        if (note.getReview() != null) dueOn = note.getReview().getDueOn();
        else if (note.getUpdatedAt() != null && note.getUpdatedAt().toLocalDate().isBefore(today)) {
            dueOn = note.getUpdatedAt().toLocalDate();
        }
        return item(ReviewItemType.NOTE, note.getId(), note.getTitle(), note.getContent(), "Note", dueOn, today);
    }

    private static ReviewItemDTO toItem(Topic topic, LocalDate today) {
        return item(ReviewItemType.TOPIC, topic.getId(), topic.getTitle(), topic.getDescription(),
            topic.getSubject().getName(), topic.getReview().getDueOn(), today);
    }

    private static ReviewItemDTO item(ReviewItemType type, Long id, String title, String content, String source,
                                      LocalDate dueOn, LocalDate today) {
        long overdue = Math.max(0, ChronoUnit.DAYS.between(dueOn, today));
        return ReviewItemDTO.builder()
            .type(type).id(id).title(title).content(content)
            .subtitle(source + (overdue == 0 ? " · Due today" : " · " + overdue + (overdue == 1 ? " day" : " days") + " overdue"))
            .dueOn(dueOn).overdueDays(overdue).urgent(overdue >= URGENT_AFTER_DAYS)
            .build();
    }
}
