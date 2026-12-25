package com.intellecta.intellecta_backend.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** The latest schedule a user generated. Kept so that the study time it planned can be compared with the time studied. */
@Entity
@Table(name = "study_plans")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StudyPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private double hoursPerDay;

    @ElementCollection
    @CollectionTable(name = "study_plan_blocks", joinColumns = @JoinColumn(name = "study_plan_id"))
    @OrderColumn(name = "position")
    @Builder.Default
    private List<StudyPlanBlock> blocks = new ArrayList<>();
}
