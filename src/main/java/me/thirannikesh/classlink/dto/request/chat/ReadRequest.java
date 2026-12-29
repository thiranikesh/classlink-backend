package me.thirannikesh.classlink.dto.request.chat;

import jakarta.validation.constraints.NotNull;

public record ReadRequest(@NotNull Long messageId) {
}
