package me.thirannikesh.classlink.dto.request.classes;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.entity.classes.Medium;

/** The version and status are needed only to change a class. A new one is always active. */
public record ClassRequest(
		Long version,
		@NotBlank @Size(max = 150) String name,
		@NotBlank @Size(max = 100) String subject,
		@NotNull @Min(1) @Max(13) Integer grade,
		@NotNull Medium medium,
		@NotNull Long teacherId,
		@NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal monthlyFee,
		@NotNull @Min(1) @Max(5000) Integer capacity,
		@NotNull LocalDate startDate,
		ClassStatus status) {
}
