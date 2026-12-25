package com.intellecta.intellecta_backend.dto.request;

import jakarta.validation.constraints.NotBlank;

public record ClassroomCallbackRequest(@NotBlank String code, @NotBlank String state) {
}
