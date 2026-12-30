package me.thirannikesh.classlink.dto.request.exam;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Only the students listed are changed. One with neither marks nor absent becomes unmarked again. */
public record MarksRequest(@NotNull Long version, @NotNull @Size(max = 5000) List<@NotNull @Valid Entry> marks) {

	public record Entry(@NotNull Long studentId, @Digits(integer = 4, fraction = 2) BigDecimal marks,
			@NotNull Boolean absent) {
	}
}
