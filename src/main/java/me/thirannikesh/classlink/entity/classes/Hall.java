package me.thirannikesh.classlink.entity.classes;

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

@Getter
@Setter
@Entity
@BatchSize(size = 100)
@Table(name = "hall")
public class Hall extends TenantEntity {

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private int capacity;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
