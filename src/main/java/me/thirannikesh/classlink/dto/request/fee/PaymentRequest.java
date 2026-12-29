package me.thirannikesh.classlink.dto.request.fee;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.fee.PaymentMethod;

/** The key is a UUID made for each payment form. Sending the same payment again returns the first receipt. */
public record PaymentRequest(
		@NotNull Long studentId,
		@NotNull PaymentMethod method,
		@Size(max = 100) String reference,
		@NotNull @Pattern(regexp = "[0-9a-fA-F-]{36}") String key,
		@NotEmpty @Size(max = 100) List<@NotNull @Valid Item> items) {

	public record Item(
			@NotNull Long feeRecordId,
			@NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal amount) {
	}
}
