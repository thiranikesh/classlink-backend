package me.thirannikesh.classlink.entity.account;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "platform_admin")
public class PlatformAdmin extends BaseEntity implements LoginAccount {

	@Column(nullable = false)
	private String email;

	@Column(nullable = false)
	private String fullName;

	@Column(nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private AccountStatus status = AccountStatus.ACTIVE;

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

	@Override
	public Role getRole() {
		return Role.PLATFORM_ADMIN;
	}

	@Override
	public Long getInstituteId() {
		return null;
	}

	@Override
	public Language getLanguage() {
		return Language.EN;
	}
}
