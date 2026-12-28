package me.thirannikesh.classlink.dto.request.classes;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The reason is part of the SMS, so it is kept short. */
public record SessionMoveRequest(
		@NotNull Long version,
		@NotNull LocalDate date,
		@NotNull LocalTime startTime,
		@NotNull LocalTime endTime,
		@NotNull Long hallId,
		@NotBlank @Size(max = 100) String reason) {
}
