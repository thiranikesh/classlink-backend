package me.thirannikesh.classlink.dto.request.onlinetest;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Always holds all questions, in their order. The version is needed only to change a test. */
public record TestRequest(
		Long version,
		@NotBlank @Size(max = 100) String title,
		@NotNull Instant opensAt,
		@NotNull Instant closesAt,
		@NotNull @Min(1) @Max(300) Integer minutes,
		@NotNull @Size(max = 50) List<@NotNull @Valid QuestionRequest> questions) {
}
