package me.thirannikesh.classlink.dto.request.onlinetest;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;

public record TestClosingRequest(@NotNull Long version, @NotNull Instant closesAt) {
}
