package com.intellecta.intellecta_backend.dto.response;

import java.time.LocalDate;
import java.util.List;

/** nextDueOn is the first review after today, or null when none is planned. */
public record ReviewQueueResponse(List<ReviewItemDTO> due, LocalDate nextDueOn) {}
