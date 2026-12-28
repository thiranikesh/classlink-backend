package me.thirannikesh.classlink.entity.account;

import java.time.Instant;

/** What login needs to know about any account, whether an institute user or a platform admin. */
public interface LoginAccount {

	Long getId();

	/** Null for platform admins. */
	Long getInstituteId();

	String getFullName();

	Role getRole();

	Language getLanguage();

	AccountStatus getStatus();

	String getPasswordHash();

	int getTokenVersion();

	int getFailedAttempts();

	void setFailedAttempts(int failedAttempts);

	Instant getLockedUntil();

	void setLockedUntil(Instant lockedUntil);
}
