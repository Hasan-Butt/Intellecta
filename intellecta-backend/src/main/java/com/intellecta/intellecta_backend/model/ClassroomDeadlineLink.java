package com.intellecta.intellecta_backend.model;

import jakarta.persistence.*;
import lombok.*;

/** Like {@link ClassroomCourseLink}, for a piece of coursework imported as an exam. */
@Entity
@Table(name = "classroom_deadline_links",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "google_course_id", "google_work_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ClassroomDeadlineLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "google_course_id", nullable = false, length = 64)
    private String googleCourseId;

    @Column(name = "google_work_id", nullable = false, length = 64)
    private String googleWorkId;

    @Column(nullable = false)
    private Long examId;
}
