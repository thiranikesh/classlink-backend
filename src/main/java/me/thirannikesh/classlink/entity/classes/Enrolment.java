package me.thirannikesh.classlink.entity.classes;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.student.Student;

/** A student in a class. It is ended, never deleted, so its history stays (CLS-8). */
@Getter
@Setter
@Entity
@Table(name = "enrolment")
public class Enrolment extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@Column(nullable = false, updatable = false)
	private LocalDate startDate;

	/** The day the student left. From this day on their seat is free. */
	private LocalDate endDate;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
