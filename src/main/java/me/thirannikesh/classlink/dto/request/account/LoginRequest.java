package me.thirannikesh.classlink.dto.request.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The institute code is left out only by platform admins. */
public record LoginRequest(
		@Size(max = 20) String instituteCode,
		@NotBlank @Size(max = 190) String username,
		@NotBlank @Size(max = 72) String password) {
}
