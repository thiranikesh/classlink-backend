package me.thirannikesh.classlink.entity.classes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.BatchSize;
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
import me.thirannikesh.classlink.entity.account.UserAccount;

/** Stored in the table "class". Java already has a type with that name. */
@Getter
@Setter
@Entity
@BatchSize(size = 100)
@Table(name = "class")
public class TuitionClass extends TenantEntity {

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String subject;

	@Column(nullable = false)
	private int grade;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private Medium medium;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "teacher_id", nullable = false)
	private UserAccount teacher;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal monthlyFee;

	@Column(nullable = false)
	private int capacity;

	@Column(nullable = false)
	private LocalDate startDate;

	/** An inactive class is closed: it has no timetable and no enrolled students. */
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private ClassStatus status = ClassStatus.ACTIVE;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
