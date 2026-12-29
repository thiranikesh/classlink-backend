package me.thirannikesh.classlink.entity.exam;

import java.time.Instant;
import java.time.LocalDate;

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
import me.thirannikesh.classlink.entity.classes.TuitionClass;

/** The version covers the marks too, so two people cannot overwrite each other's marks. */
@Getter
@Setter
@Entity
@Table(name = "exam")
public class Exam extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@Column(nullable = false)
	private String title;

	/** Students enrolled on this day sit the exam. */
	@Column(nullable = false)
	private LocalDate examDate;

	@Column(nullable = false)
	private int totalMarks;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private ExamStatus status = ExamStatus.DRAFT;

	private Instant publishedAt;

	/** Set whenever a mark changes, which also raises the version. */
	private Instant marksSavedAt;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;
}
