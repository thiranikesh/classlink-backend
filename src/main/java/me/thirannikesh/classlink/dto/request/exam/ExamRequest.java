package me.thirannikesh.classlink.dto.request.exam;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The version is needed only to change an exam. */
public record ExamRequest(
		Long version,
		@NotBlank @Size(max = 100) String title,
		@NotNull LocalDate examDate,
		@NotNull @Min(1) @Max(1000) Integer totalMarks) {
}
