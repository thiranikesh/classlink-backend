package me.thirannikesh.classlink.dto.request.classes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sent as a form together with the file. A material has either a file or a link. */
public record MaterialCreateRequest(
		@NotBlank @Size(max = 150) String title,
		@Size(max = 100) String topic,
		@Size(max = 1000) String description,
		@Size(max = 1000) String link) {
}
