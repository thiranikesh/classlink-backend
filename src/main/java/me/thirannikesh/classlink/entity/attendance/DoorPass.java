package me.thirannikesh.classlink.entity.attendance;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.student.Student;

/** Lets a locked student in for the rest of the day. Absences before it no longer count (ATT-18). */
@Getter
@Entity
@Table(name = "door_pass")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DoorPass extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	/** Local time in Sri Lanka, like the times of classes. */
	@Column(nullable = false, updatable = false)
	@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
	private LocalDateTime givenAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "given_by", nullable = false, updatable = false)
	private UserAccount givenBy;

	@Column(nullable = false, updatable = false)
	private String reason;

	public DoorPass(Student student, LocalDateTime givenAt, UserAccount givenBy, String reason) {
		this.student = student;
		this.givenAt = givenAt;
		this.givenBy = givenBy;
		this.reason = reason;
	}
}
