package com.intellecta.intellecta_backend.dto.request;

import com.intellecta.intellecta_backend.enums.TopicStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TopicRequest {
    @NotBlank @Size(max = 200)
    private String title;

    @Size(max = 255) // topics.description is VARCHAR(255)
    private String description;

    private TopicStatus status;
    private Long examId; // optional — null means general topic
}