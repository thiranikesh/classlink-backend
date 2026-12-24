package me.thirannikesh.classlink.entity;

import org.hibernate.annotations.TenantId;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;

/** Base of every record owned by an institute. Hibernate fills in and filters by the institute. */
@Getter
@MappedSuperclass
public abstract class TenantEntity extends BaseEntity {

	@TenantId
	@Column(nullable = false, updatable = false)
	private Long instituteId;
}
