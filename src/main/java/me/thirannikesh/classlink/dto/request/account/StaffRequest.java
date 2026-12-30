package me.thirannikesh.classlink.dto.request.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;

public record StaffRequest(
		@NotBlank @Size(max = 150) String fullName,
		@NotBlank @Email @Size(max = 190) String email,
		@NotBlank @Size(max = 20) String mobile,
		@NotNull Role role,
		@NotNull Language language) {
}
