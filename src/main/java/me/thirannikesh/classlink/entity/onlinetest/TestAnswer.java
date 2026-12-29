package me.thirannikesh.classlink.entity.onlinetest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

@Getter
@Setter
@Entity
@Table(name = "test_answer")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TestAnswer extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "attempt_id", nullable = false, updatable = false)
	private TestAttempt attempt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "question_id", nullable = false, updatable = false)
	private TestQuestion question;

	/** The place of the chosen option, from 0. */
	@Column(nullable = false)
	private int choice;

	public TestAnswer(TestAttempt attempt, TestQuestion question) {
		this.attempt = attempt;
		this.question = question;
	}
}
