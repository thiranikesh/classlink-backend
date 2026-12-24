package me.thirannikesh.classlink.entity.audit;

import java.util.Map;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.account.Role;

/** Written once and never changed (AUD-2). */
@Getter
@Entity
@Immutable
@Table(name = "audit_log")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class AuditLog extends TenantEntity {

	private Long actorId;

	@Column(nullable = false)
	private String actorName;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private Role actorRole;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(50)")
	private AuditAction action;

	@Column(nullable = false)
	private String recordType;

	private Long recordId;

	@JdbcTypeCode(SqlTypes.JSON)
	private Map<String, Object> oldValues;

	@JdbcTypeCode(SqlTypes.JSON)
	private Map<String, Object> newValues;

	private String reason;
}
