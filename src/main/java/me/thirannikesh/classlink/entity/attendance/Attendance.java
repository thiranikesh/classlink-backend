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

/** One student at one class date: when they arrived, and when they left if they tapped again. */
@Getter
@Entity
@Table(name = "attendance")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Attendance extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "session_id", nullable = false, updatable = false)
	private ClassSession session;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private AttendanceStatus status;

	/** Local time in Sri Lanka, like the times of the class. */
	@Column(nullable = false)
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime arrivedAt;

	/** Null while the student is in class, or when they forgot to tap. */
	@Setter
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime leftAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private AttendanceMethod method;

	/** Who was at the door on arrival. */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "marked_by", nullable = false)
	private UserAccount markedBy;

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
	}
}
