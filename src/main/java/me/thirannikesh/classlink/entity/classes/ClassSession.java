package me.thirannikesh.classlink.entity.classes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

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

/** One date on which a class is held, created from the timetable (CLS-6). */
@Getter
@Setter
@Entity
@Table(name = "class_session")
public class ClassSession extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "slot_id", nullable = false)
	private TimetableSlot slot;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "hall_id", nullable = false)
	private Hall hall;

	/** The date in the timetable. Moving the class does not change it, so the daily job knows this date exists. */
	@Column(nullable = false)
	private LocalDate plannedDate;

	/** Local time in Sri Lanka. */
	@Column(nullable = false)
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime startsAt;

	@Column(nullable = false)
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime endsAt;

	/** The time and hall before the first move, or null when the class was never moved (CLS-9). */
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime originalStartsAt;

	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime originalEndsAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "original_hall_id")
	private Hall originalHall;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private SessionStatus status = SessionStatus.SCHEDULED;

	private String changeReason;

	/** Null until absences were marked (ATT-7). */
	@Enumerated(EnumType.STRING)
	@Column(columnDefinition = "varchar(20)")
	private AbsenceCheck absenceCheck;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
