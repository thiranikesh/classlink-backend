package me.thirannikesh.classlink.entity.student;

import java.time.Instant;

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

/** A card given to a student. A lost card is revoked and kept, so its number no longer works (STU-7). */
@Getter
@Entity
@Table(name = "student_card")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentCard extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	/** The number that a reader gives for this card. It is not personal data. */
	@Column(nullable = false, updatable = false)
	private String token;

	@Setter
	private Instant revokedAt;

	public StudentCard(Student student, String token) {
		this.student = student;
		this.token = token;
	}
}
