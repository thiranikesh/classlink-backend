package me.thirannikesh.classlink.entity.account;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.BaseEntity;

/** Not a TenantEntity: it is found by its hash before the institute is known. */
@Getter
@Setter
@Entity
@Table(name = "refresh_token")
public class RefreshToken extends BaseEntity {

	private Long instituteId;

	private Long userId;

	private Long platformAdminId;

	/** Shared by all tokens that come from one login. */
	@Column(nullable = false, columnDefinition = "char(36)")
	private String loginGroup;

	@Column(nullable = false, columnDefinition = "char(64)")
	private String tokenHash;

	@Column(nullable = false)
	private Instant expiresAt;

	private Instant usedAt;

	private Instant revokedAt;
}
