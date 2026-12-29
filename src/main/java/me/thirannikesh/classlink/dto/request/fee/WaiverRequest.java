package me.thirannikesh.classlink.dto.request.fee;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** The balance is the one the user saw, so that sending the form twice does not waive twice. */
public record WaiverRequest(
		@NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal amount,
		@NotNull BigDecimal balance,
		@NotBlank @Size(max = 300) String reason) {
}
