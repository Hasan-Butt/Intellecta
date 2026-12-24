package com.intellecta.intellecta_backend.dto.response;

import java.time.LocalDate;

/** nextDueOn is null when the item has finished its reviews. */
public record ReviewResultResponse(LocalDate nextDueOn) {}
