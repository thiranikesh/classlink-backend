package me.thirannikesh.classlink.dto.request.attendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The code is a card number or a student ID. The session is given only after the door page asked for it. */
public record TapRequest(
		@NotBlank @Size(max = 100) String code,
		Long sessionId) {
}
