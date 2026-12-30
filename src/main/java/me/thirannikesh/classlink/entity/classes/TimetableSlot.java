package me.thirannikesh.classlink.entity.classes;

import java.time.LocalDate;
import java.time.LocalTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

/** A weekly time. A change ends this slot and starts a new one, so past dates keep their history (CLS-10). */
@Getter
@Setter
@Entity
@Table(name = "timetable_slot")
public class TimetableSlot extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "hall_id", nullable = false, updatable = false)
	private Hall hall;

	/** 1 is Monday and 7 is Sunday. */
	@Column(nullable = false, updatable = false)
	private int dayOfWeek;

	@Column(nullable = false, updatable = false)
	// Local times. Without this type, Hibernate would shift them to UTC.
	@JdbcTypeCode(SqlTypes.LOCAL_TIME)
	private LocalTime startTime;

	@Column(nullable = false, updatable = false)
	@JdbcTypeCode(SqlTypes.LOCAL_TIME)
	private LocalTime endTime;

	@Column(nullable = false, updatable = false)
	private LocalDate validFrom;

	/** The last day, or null when no end is planned. */
	private LocalDate validTo;

	public boolean overlaps(LocalTime start, LocalTime end) {
		return startTime.isBefore(end) && endTime.isAfter(start);
	}
}
