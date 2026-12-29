package me.thirannikesh.classlink.dto.request.classes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The reason is part of the SMS, so it is kept short. */
public record SessionCancelRequest(@NotNull Long version, @NotBlank @Size(max = 100) String reason) {
}
