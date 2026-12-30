package me.thirannikesh.classlink.entity.attendance;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.classes.ClassSession;
import me.thirannikesh.classlink.entity.student.Student;

/** One student at one class date: when they arrived and left, or why they were not there. */
@Getter
@Entity
@Table(name = "attendance")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Attendance extends TenantEntity {

	/** A class can be entered this long before it starts (ATT-2). */
	public static final int OPENS_BEFORE_MIN = 60;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "session_id", nullable = false, updatable = false)
	private ClassSession session;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private AttendanceStatus status;

	/** Local time in Sri Lanka, like the times of the class. Null for a student who was not there. */
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime arrivedAt;

	/** Null while the student is in class, or when they forgot to tap. */
	@Setter
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime leftAt;

	/** Null for a student who was not there. */
	@Enumerated(EnumType.STRING)
	@Column(columnDefinition = "varchar(20)")
	private AttendanceMethod method;

	/** Who was at the door, or who excused the student. Null when the absence was marked by itself. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "marked_by")
	private UserAccount markedBy;

	/** Why the student is excused. */
	private String reason;

	public Attendance(ClassSession session, Student student) {
		this.session = session;
		this.student = student;
	}

	/** Also used again when the class was moved to a later time after the student had arrived. */
	public void arrive(LocalDateTime time, AttendanceStatus status, AttendanceMethod method, UserAccount markedBy) {
		this.arrivedAt = time;
		this.leftAt = null;
		this.status = status;
		this.method = method;
		this.markedBy = markedBy;
		this.reason = null;
	}

	/** For a student who is absent, excused or not let in. */
	public void miss(AttendanceStatus status, UserAccount markedBy, String reason) {
		this.arrivedAt = null;
		this.leftAt = null;
		this.method = null;
		this.status = status;
		this.markedBy = markedBy;
		this.reason = reason;
	}

	/** When a class is moved after a student arrived, the old arrival no longer counts. */
	public boolean hasArrived() {
		return arrivedAt != null && !arrivedAt.isBefore(session.getStartsAt().minusMinutes(OPENS_BEFORE_MIN));
	}

	/** Whether this says something about the class at its present time. */
	public boolean counts() {
		return arrivedAt == null || hasArrived();
	}
}
