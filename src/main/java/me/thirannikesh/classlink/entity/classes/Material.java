package me.thirannikesh.classlink.entity.classes;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

/** A file or a link that a teacher shares with a class (CLS-11). */
@Getter
@Setter
@Entity
@Table(name = "material")
public class Material extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@Column(nullable = false)
	private String title;

	private String topic;

	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, columnDefinition = "varchar(20)")
	private MaterialType type;

	/** Where the file is stored. It is never sent to a browser. */
	@Column(updatable = false)
	private String filePath;

	@Column(updatable = false)
	private String fileName;

	@Column(updatable = false)
	private Long fileSize;

	@Column(updatable = false)
	private String link;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
