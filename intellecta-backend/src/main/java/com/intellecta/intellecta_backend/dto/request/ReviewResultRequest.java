package com.intellecta.intellecta_backend.dto.request;

import jakarta.validation.constraints.NotNull;

public record ReviewResultRequest(@NotNull Boolean remembered) {}
