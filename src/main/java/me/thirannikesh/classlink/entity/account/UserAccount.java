package me.thirannikesh.classlink.entity.account;

import java.time.Instant;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

@Getter
@Setter
@Entity
@BatchSize(size = 100)
@Table(name = "user_account")
public class UserAccount extends TenantEntity implements LoginAccount {

	@Column(nullable = false)
	private String username;

	@Column(nullable = false)
	private String fullName;

	/** Null until the user sets a password with a one-time code. */
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private Role role;

	private String mobile;

	private String email;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(5)")
	private Language language = Language.EN;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private AccountStatus status = AccountStatus.ACTIVE;

	/** Raised to cancel every access token already issued to this user (ACC-6). */
	@Column(nullable = false)
	private int tokenVersion;

	@Column(nullable = false)
	private int failedAttempts;

	private Instant lockedUntil;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
