package com.intellecta.intellecta_backend.dto.response;

import java.time.Instant;

public record PracticeQuizSummary(Long id, String title, int questionCount, Instant createdAt) {}
