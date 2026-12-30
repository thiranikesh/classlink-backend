package me.thirannikesh.classlink.security;

import me.thirannikesh.classlink.entity.account.Role;

/** The logged-in user. Controllers receive it with @AuthenticationPrincipal. */
public record CurrentUser(long id, Long instituteId, Role role, String fullName) {
}
