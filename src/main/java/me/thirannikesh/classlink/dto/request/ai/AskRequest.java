package me.thirannikesh.classlink.dto.request.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AskRequest(@NotNull Long classId, @NotBlank @Size(max = 500) String question) {
}
