package me.thirannikesh.classlink.dto.request.student;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.student.Gender;

/** Consent must be given before a student is registered (NFR-6). */
public record StudentRequest(
		@NotBlank @Size(max = 150) String fullName,
		@NotNull @Past LocalDate dateOfBirth,
		Gender gender,
		@NotBlank @Size(max = 150) String school,
		@NotNull @Min(1) @Max(13) Integer grade,
		@NotBlank @Size(max = 300) String address,
		@Size(max = 20) String mobile,
		Language language,
		@NotNull @Size(max = 4) List<@NotNull @Valid StudentParentRequest> parents,
		@Size(max = 20) List<@NotNull Long> classIds,
		@Size(max = 100) @Pattern(regexp = CardRequest.NUMBER) String cardNumber,
		@AssertTrue boolean consentGiven,
		boolean allowDuplicate,
		Boolean allowOverlap) {
}
