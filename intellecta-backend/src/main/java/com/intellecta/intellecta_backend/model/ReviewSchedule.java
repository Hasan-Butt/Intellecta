package com.intellecta.intellecta_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** When something is due for review next. Each successful review waits longer than the one before. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ReviewSchedule {

    private static final int[] INTERVAL_DAYS = {1, 3, 7, 14};

    /** Position in INTERVAL_DAYS of the wait that ends on dueOn. */
    @Column(name = "review_step")
    private Integer step;

    @Column(name = "review_due_on")
    private LocalDate dueOn;

    public static ReviewSchedule start(LocalDate today) {
        return at(0, today);
    }

    /** The schedule after a successful review, or null when that was the last one. */
    public static ReviewSchedule next(ReviewSchedule current, LocalDate today) {
        int step = current == null ? 0 : current.step + 1;
        return step < INTERVAL_DAYS.length ? at(step, today) : null;
    }

    private static ReviewSchedule at(int step, LocalDate today) {
        return new ReviewSchedule(step, today.plusDays(INTERVAL_DAYS[step]));
    }
}
