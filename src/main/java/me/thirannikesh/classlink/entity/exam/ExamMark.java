package me.thirannikesh.classlink.entity.exam;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.student.Student;

@Getter
@Entity
@Table(name = "exam_mark")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamMark extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "exam_id", nullable = false, updatable = false)
	private Exam exam;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	/** Null when the student was absent. */
	@Column(precision = 6, scale = 2)
	private BigDecimal marks;

	@Column(nullable = false)
	private boolean absent;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;

	public ExamMark(Exam exam, Student student) {
		this.exam = exam;
		this.student = student;
	}

	/** Null means absent. */
	public void setResult(BigDecimal marks) {
		this.marks = marks;
		this.absent = marks == null;
	}
}
