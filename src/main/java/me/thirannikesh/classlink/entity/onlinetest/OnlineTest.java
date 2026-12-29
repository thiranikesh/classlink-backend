package me.thirannikesh.classlink.entity.onlinetest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.exam.Exam;

/** A multiple-choice test. After it closes, its marks are saved as an ordinary exam (TST-6). */
@Getter
@Setter
@Entity
@Table(name = "online_test")
public class OnlineTest extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "class_id", nullable = false, updatable = false)
	private TuitionClass tuitionClass;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private Instant opensAt;

	@Column(nullable = false)
	private Instant closesAt;

	/** The time each student has from the moment they start. */
	@Column(nullable = false)
	private int minutes;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private TestStatus status = TestStatus.DRAFT;

	/** Null until the test has been marked. */
	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "exam_id")
	private Exam exam;

	@OneToMany(mappedBy = "test", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("position")
	private List<TestQuestion> questions = new ArrayList<>();

	/** Set on every change, so that a changed question raises the version too. */
	@Column(nullable = false)
	private Instant updatedAt;

	@Version
	private long version;

	public int totalMarks() {
		return questions.stream().mapToInt(TestQuestion::getMarks).sum();
	}
}
