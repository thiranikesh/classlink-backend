package me.thirannikesh.classlink.dto.response.account;

import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;

/** The institute fields are null for platform admins. */
public record UserResponse(long id, String fullName, Role role, Language language, String instituteCode,
		String instituteName) {
}
