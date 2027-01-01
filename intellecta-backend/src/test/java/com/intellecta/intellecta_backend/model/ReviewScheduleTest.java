package com.intellecta.intellecta_backend.model;

import com.intellecta.intellecta_backend.enums.TopicStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static com.intellecta.intellecta_backend.enums.TopicStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class ReviewScheduleTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 3, 1);

    private final Topic topic = Topic.builder().title("Vectors").build();

    private LocalDate dueAfter(TopicStatus status, LocalDate day) {
        topic.changeStatus(status, day);
        return topic.getReview() == null ? null : topic.getReview().getDueOn();
    }

    @Test
    void reviewsComeAfterOneThreeSevenAndFourteenDaysThenStop() {
        ReviewSchedule schedule = ReviewSchedule.start(TODAY);
        LocalDate day = TODAY;
        for (int wait : new int[] {1, 3, 7, 14}) {
            assertThat(schedule.getDueOn()).isEqualTo(day.plusDays(wait));
            day = schedule.getDueOn();
            schedule = ReviewSchedule.next(schedule, day);
        }
        assertThat(schedule).isNull();
    }

    @Test
    void aLateReviewCountsFromTheDayItWasDone() {
        LocalDate late = TODAY.plusDays(20);

        assertThat(ReviewSchedule.next(ReviewSchedule.start(TODAY), late).getDueOn()).isEqualTo(late.plusDays(3));
    }

    @Test
    void onlyLearningATopicStartsItsReviews() {
        assertThat(dueAfter(IN_PROGRESS, TODAY)).isNull();
        assertThat(dueAfter(REVIEWED, TODAY)).isEqualTo(TODAY.plusDays(1));
        assertThat(dueAfter(MASTERED, TODAY.plusDays(1))).as("progress is kept").isEqualTo(TODAY.plusDays(1));
        assertThat(dueAfter(IN_PROGRESS, TODAY.plusDays(2))).isNull();
        assertThat(dueAfter(MASTERED, TODAY.plusDays(3))).isEqualTo(TODAY.plusDays(4));
    }

    @Test
    void savingAnUnchangedStatusDoesNotRestartFinishedReviews() {
        topic.changeStatus(MASTERED, TODAY);
        topic.setReview(null);

        assertThat(dueAfter(MASTERED, TODAY.plusDays(40))).isNull();
    }
}
