package me.thirannikesh.classlink.entity.student;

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

@Getter
@Setter
@Entity
@Table(name = "student_parent")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentParent extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "student_id", nullable = false, updatable = false)
	private Student student;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "parent_id", nullable = false, updatable = false)
	private Parent parent;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, columnDefinition = "varchar(20)")
	private Relationship relationship;

	@Column(name = "is_primary", nullable = false)
	private boolean primary;

	public StudentParent(Student student, Parent parent) {
		this.student = student;
		this.parent = parent;
	}
}
