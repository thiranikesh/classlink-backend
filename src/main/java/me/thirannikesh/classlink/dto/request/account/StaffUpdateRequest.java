package me.thirannikesh.classlink.dto.request.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.Role;

/** The email is the username, so it cannot be changed here. */
public record StaffUpdateRequest(
		@NotBlank @Size(max = 150) String fullName,
		@NotBlank @Size(max = 20) String mobile,
		@NotNull Role role,
		@NotNull AccountStatus status) {
}
