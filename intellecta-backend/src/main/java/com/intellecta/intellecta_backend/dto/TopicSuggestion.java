package com.intellecta.intellecta_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A topic that is not saved yet: suggested by AI, or confirmed by the student. */
public record TopicSuggestion(@NotBlank @Size(max = 200) String title, @Size(max = 255) String description) {}
