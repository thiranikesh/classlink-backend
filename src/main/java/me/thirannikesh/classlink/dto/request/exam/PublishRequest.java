package me.thirannikesh.classlink.dto.request.exam;

import jakarta.validation.constraints.NotNull;

public record PublishRequest(@NotNull Long version) {
}
