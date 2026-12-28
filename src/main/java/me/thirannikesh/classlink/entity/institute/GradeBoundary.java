package me.thirannikesh.classlink.entity.institute;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

@Getter
@Setter
@Entity
@Table(name = "grade_boundary")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class GradeBoundary extends TenantEntity {

	@Column(nullable = false)
	private String grade;

	@Column(nullable = false)
	private int minPercentage;
}
