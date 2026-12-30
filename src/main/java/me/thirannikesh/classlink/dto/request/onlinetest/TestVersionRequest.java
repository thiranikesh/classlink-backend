package me.thirannikesh.classlink.dto.request.onlinetest;

import jakarta.validation.constraints.NotNull;

public record TestVersionRequest(@NotNull Long version) {
}
