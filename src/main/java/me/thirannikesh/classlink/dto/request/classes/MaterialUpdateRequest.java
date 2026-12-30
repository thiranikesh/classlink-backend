package me.thirannikesh.classlink.dto.request.classes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The file or link itself cannot be changed. A new version is added as a new material. */
public record MaterialUpdateRequest(
		@NotNull Long version,
		@NotBlank @Size(max = 150) String title,
		@Size(max = 100) String topic,
		@Size(max = 1000) String description) {
}
