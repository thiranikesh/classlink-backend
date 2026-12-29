package me.thirannikesh.classlink.dto.request.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The first message. The parent is used only when a teacher writes. A parent always writes as themselves. */
public record ConversationRequest(@NotNull Long classId, @NotNull Long studentId, Long parentId,
		@NotBlank @Size(max = 1000) String text) {
}
