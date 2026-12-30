package me.thirannikesh.classlink.dto.request.onlinetest;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The correct option is given by its place, from 0. */
public record QuestionRequest(
		@NotBlank @Size(max = 1000) String text,
		@NotNull @Size(min = 2, max = 5) List<@NotBlank @Size(max = 300) String> options,
		@NotNull @Min(0) @Max(4) Integer correctOption,
		@NotNull @Min(1) @Max(20) Integer marks,
		@Size(max = 1000) String explanation) {
}
