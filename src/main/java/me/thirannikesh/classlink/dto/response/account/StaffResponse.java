package me.thirannikesh.classlink.dto.response.account;

import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.Role;

public record StaffResponse(long id, String fullName, String email, String mobile, Role role, AccountStatus status,
		boolean passwordSet) {
}
