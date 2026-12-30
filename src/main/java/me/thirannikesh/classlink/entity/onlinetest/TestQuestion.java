package me.thirannikesh.classlink.entity.onlinetest;

import java.util.List;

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
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

/** Never changes once a student has started, so an answer can refer to an option by its place. */
@Getter
@Setter
@Entity
@Table(name = "test_question")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TestQuestion extends TenantEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "test_id", nullable = false, updatable = false)
	private OnlineTest test;

	@Column(nullable = false)
	private int position;

	@Column(nullable = false)
	private String text;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private List<String> options;

	/** The place of the correct option, from 0. Students must not receive it before the marks are published. */
	@Column(nullable = false)
	private int correctOption;

	@Column(nullable = false)
	private int marks;

	private String explanation;

	public TestQuestion(OnlineTest test, int position) {
		this.test = test;
		this.position = position;
	}
}
