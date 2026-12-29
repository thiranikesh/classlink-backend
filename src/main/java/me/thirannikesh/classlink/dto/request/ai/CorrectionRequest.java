package me.thirannikesh.classlink.dto.request.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CorrectionRequest(@NotNull Long version, @NotBlank @Size(max = 2000) String correction) {
}
