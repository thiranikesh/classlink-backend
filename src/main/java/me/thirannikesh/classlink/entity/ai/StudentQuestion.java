package me.thirannikesh.classlink.entity.ai;

import java.time.Instant;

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
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.student.Student;

/** A question a student asked the AI about the subject of a class. */
@Getter
@Setter
@Entity
@Table(name = "student_question")
public class StudentQuestion extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@Column(nullable = false, updatable = false)
	private String question;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, columnDefinition = "varchar(20)")
	private AnswerKind kind;

	@Column(updatable = false, columnDefinition = "text")
	private String answer;

	/** Set when the student says the answer looks wrong. */
	private Instant reportedAt;

	/** Written by the teacher. The student sees it above the answer. */
	private String correction;

	private Instant correctedAt;

	@Version
	private long version;
}
