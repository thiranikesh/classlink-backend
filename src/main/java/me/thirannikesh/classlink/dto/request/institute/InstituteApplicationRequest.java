package me.thirannikesh.classlink.dto.request.institute;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.account.Language;

public record InstituteApplicationRequest(
		@NotBlank @Size(max = 150) String name,
		@NotBlank @Pattern(regexp = "[a-z][a-z0-9]{2,11}") String code,
		@NotBlank @Size(max = 300) String address,
		@NotBlank @Size(max = 20) String contactPhone,
		@NotBlank @Size(max = 150) String ownerName,
		@NotBlank @Size(max = 20) String ownerMobile,
		@NotBlank @Email @Size(max = 190) String ownerEmail,
		@NotNull Language language,
		@NotBlank @Pattern(regexp = "\\d{6}") String verificationCode) {
}
