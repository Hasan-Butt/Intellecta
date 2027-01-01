package com.intellecta.intellecta_backend.dto.response;

import com.intellecta.intellecta_backend.enums.ReviewItemType;
import lombok.*;

import java.time.LocalDate;

@Data @Builder
public class ReviewItemDTO {
    private ReviewItemType type; // ids are only unique within a type
    private Long    id;
    private String  title;
    private String  content;     // HTML for a note, plain text for a topic
    private String  subtitle;
    private LocalDate dueOn;
    private long    overdueDays;
    private boolean urgent;
}
