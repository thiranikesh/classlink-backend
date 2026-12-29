package me.thirannikesh.classlink.entity.onlinetest;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;
import me.thirannikesh.classlink.entity.student.Student;

/** One student taking a test. A student has at most one (TST-4). */
@Getter
@Setter
@Entity
@Table(name = "test_attempt")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TestAttempt extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "test_id", nullable = false, updatable = false)
	private OnlineTest test;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@Column(nullable = false, updatable = false)
	private Instant startedAt;

	/** Null while the student is working, or when they never pressed submit. */
	private Instant submittedAt;

	@OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL)
	private List<TestAnswer> answers = new ArrayList<>();

	public TestAttempt(OnlineTest test, Student student, Instant startedAt) {
		this.test = test;
		this.student = student;
		this.startedAt = startedAt;
	}

	/** The time limit, or the closing time when that comes first. */
	public Instant endsAt() {
		Instant limit = startedAt.plus(Duration.ofMinutes(test.getMinutes()));
		return limit.isBefore(test.getClosesAt()) ? limit : test.getClosesAt();
	}

	public boolean isOver(Instant now) {
		return submittedAt != null || !now.isBefore(endsAt());
	}
}
