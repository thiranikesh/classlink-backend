package me.thirannikesh.classlink.dto.request.student;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.student.Relationship;

/** The ID is given only for a parent who is already linked to this student. The language is for a new login. */
public record StudentParentRequest(
		Long id,
		@NotBlank @Size(max = 150) String fullName,
		@NotBlank @Size(max = 20) String mobile,
		@NotNull Relationship relationship,
		boolean primary,
		Language language) {
}
