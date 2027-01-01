package com.intellecta.intellecta_backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

/** A practice quiz without its id: an unsaved draft, or what the student saves after reviewing it. */
public record PracticeQuizContent(
        @NotBlank @Size(max = 200) String title,
        @NotEmpty @Size(max = 30) List<@Valid @NotNull Question> questions) {

    public record Question(
            @NotBlank @Size(max = 1000) String text,
            @NotNull @Size(min = 2, max = 6) List<@NotBlank @Size(max = 500) String> options,
            @Min(0) int correctOptionIndex,
            @Size(max = 2000) String explanation) {

        @AssertTrue(message = "The correct answer must be one of the options")
        public boolean isAnswerAmongOptions() {
            return options == null || correctOptionIndex < options.size();
        }
    }
}
