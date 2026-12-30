package me.thirannikesh.classlink.dto.request.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordCodeRequest(
		@NotBlank @Size(max = 20) String instituteCode,
		@NotBlank @Size(max = 190) String username) {
}
