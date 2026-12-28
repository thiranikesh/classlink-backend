package me.thirannikesh.classlink.dto.request.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SetPasswordRequest(
		@NotBlank @Size(max = 20) String instituteCode,
		@NotBlank @Size(max = 190) String username,
		@NotBlank @Pattern(regexp = "\\d{6}") String code,
		@NotBlank @Size(min = 8, max = 72) String newPassword) {
}
