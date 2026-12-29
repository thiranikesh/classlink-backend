package me.thirannikesh.classlink.dto.request.exam;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Changes one published mark (EXM-8). */
public record MarkCorrectionRequest(
		@NotNull Long version,
		@Digits(integer = 4, fraction = 2) BigDecimal marks,
		@NotNull Boolean absent,
		@NotBlank @Size(max = 200) String reason,
		@NotNull Boolean sendSms) {
}
