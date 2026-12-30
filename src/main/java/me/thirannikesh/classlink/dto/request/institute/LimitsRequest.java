package me.thirannikesh.classlink.dto.request.institute;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record LimitsRequest(
		@NotNull @Min(0) @Max(1_000_000) Integer smsLimit,
		@NotNull @Min(0) @Max(1_000_000) Integer aiLimit) {
}
