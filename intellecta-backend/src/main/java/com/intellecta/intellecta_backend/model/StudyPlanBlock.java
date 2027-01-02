package com.intellecta.intellecta_backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.time.LocalDate;

/** How long to study one course on one day. A block whose course was deleted is ignored. */
@Embeddable
@Getter @NoArgsConstructor @AllArgsConstructor
public class StudyPlanBlock {

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "study_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int minutes;
}
