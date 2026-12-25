package com.intellecta.intellecta_backend.dto.request;

import com.intellecta.intellecta_backend.dto.TopicSuggestion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** examId is optional: without it the topics are general. */
public record TopicBulkCreateRequest(
        Long examId,
        @NotEmpty @Size(max = 60) List<@Valid @NotNull TopicSuggestion> topics) {}
