package me.thirannikesh.classlink.dto.request.classes;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The version is needed only to change a hall. */
public record HallRequest(
		Long version,
		@NotBlank @Size(max = 100) String name,
		@NotNull @Min(1) @Max(5000) Integer capacity) {
}
