package com.intellecta.intellecta_backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PracticeQuizDraftRequest(@NotNull Long noteId, @Min(1) @Max(10) int questionCount) {}
