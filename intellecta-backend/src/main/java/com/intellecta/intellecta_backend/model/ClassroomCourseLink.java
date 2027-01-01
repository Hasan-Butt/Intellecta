package com.intellecta.intellecta_backend.model;

import jakarta.persistence.*;
import lombok.*;

/**
 * Remembers which course a Google course was imported as, so a re-sync updates it
 * instead of adding it again. courseId is deliberately not a foreign key: when the
 * student deletes the course, the link stays and the next sync does not bring it back.
 */
@Entity
@Table(name = "classroom_course_links",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "google_course_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ClassroomCourseLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "google_course_id", nullable = false, length = 64)
    private String googleCourseId;

    @Column(nullable = false)
    private Long courseId;

    /** False when the student had already set an exam date, which a sync must not overwrite. */
    @Column(nullable = false)
    private boolean managesExamDate;
}
