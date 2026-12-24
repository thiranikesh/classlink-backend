package me.thirannikesh.classlink.entity.institute;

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
@Table(name = "institute")
public class Institute extends BaseEntity {

	@Column(nullable = false, updatable = false)
	private String code;

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String address;

	@Column(nullable = false)
	private String contactPhone;

	private String logoPath;

	private String receiptFooter;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private InstituteStatus status = InstituteStatus.PENDING;

	private String rejectionReason;

	@Column(nullable = false)
	private int smsLimit;

	@Column(nullable = false)
	private int aiLimit;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
