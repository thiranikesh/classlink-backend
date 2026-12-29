package me.thirannikesh.classlink.dto.request.onlinetest;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.classes.Medium;
import me.thirannikesh.classlink.entity.onlinetest.Difficulty;

public record AiQuestionsRequest(
		@NotBlank @Size(max = 200) String topic,
		@NotNull Medium language,
		@NotNull Difficulty difficulty,
		@NotNull @Min(1) @Max(10) Integer count) {
}
