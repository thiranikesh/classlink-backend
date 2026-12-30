package me.thirannikesh.classlink.dto.request.institute;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.institute.JoinFeeRule;

/** The version is the one last read, so that two owners cannot silently overwrite each other. */
public record SettingsRequest(
		@NotNull Long version,
		@NotBlank @Size(max = 150) String name,
		@NotBlank @Size(max = 300) String address,
		@NotBlank @Size(max = 20) String contactPhone,
		@Size(max = 300) String receiptFooter,
		@NotNull JoinFeeRule joinFeeRule,
		@NotNull @Min(1) @Max(28) Integer dueDay,
		@NotNull @Min(0) @Max(120) Integer lateAfterMin,
		@NotNull @Min(5) @Max(180) Integer absentAfterMin,
		@NotNull Boolean showRank,
		@NotNull @Min(0) @Max(100) Integer attendanceAlertRate,
		@NotNull Boolean studentAiEnabled,
		@NotNull @Min(0) @Max(100) Integer studentAiDailyLimit,
		@NotNull Boolean paymentSmsEnabled,
		@NotNull Boolean arrivalSmsEnabled,
		@NotNull Boolean departureSmsEnabled,
		@NotNull Boolean absenceSmsEnabled,
		@NotNull Boolean latePaymentSmsEnabled,
		@NotNull Boolean feeLockEnabled,
		@NotNull @Min(0) @Max(90) Integer feeLockDays,
		@NotNull Boolean absenceLockEnabled,
		@NotNull @Min(1) @Max(20) Integer absenceLockCount,
		@NotEmpty @Size(max = 10) List<@Valid @NotNull Grade> grades) {

	public record Grade(
			@NotBlank @Size(max = 5) String grade,
			@NotNull @Min(0) @Max(100) Integer minPercentage) {
	}
}
