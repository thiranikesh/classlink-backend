package me.thirannikesh.classlink.dto.request.onlinetest;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AnswerRequest(@NotNull @Min(0) @Max(4) Integer choice) {
}
