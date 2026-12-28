package me.thirannikesh.classlink.dto.request.classes;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Day 1 is Monday. The time applies from the given date on. */
public record SlotRequest(
		@NotNull @Min(1) @Max(7) Integer dayOfWeek,
		@NotNull LocalTime startTime,
		@NotNull LocalTime endTime,
		@NotNull Long hallId,
		@NotNull LocalDate from) {
}
