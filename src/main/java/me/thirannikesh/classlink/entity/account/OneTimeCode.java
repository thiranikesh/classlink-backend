package me.thirannikesh.classlink.entity.account;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.BaseEntity;

/** Not a TenantEntity: people applying for an institute do not have one yet. */
@Getter
@Setter
@Entity
@Table(name = "one_time_code")
public class OneTimeCode extends BaseEntity {

	private Long instituteId;

	private Long userId;

	@Column(nullable = false)
	private String mobile;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private CodePurpose purpose;

	@Column(nullable = false)
	private String codeHash;

	@Column(nullable = false)
	private int attempts;

	@Column(nullable = false)
	private Instant expiresAt;

	private Instant usedAt;
}
