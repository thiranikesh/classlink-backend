package me.thirannikesh.classlink.entity.student;

import java.time.Instant;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

/** A parent or guardian, who may have several children in the institute (STU-4). */
@Getter
@Setter
@Entity
@BatchSize(size = 100)
@Table(name = "parent")
public class Parent extends TenantEntity {

	@Column(nullable = false)
	private String fullName;

	@Column(nullable = false)
	private String mobile;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
