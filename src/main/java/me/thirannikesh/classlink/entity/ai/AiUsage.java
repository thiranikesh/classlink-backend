package me.thirannikesh.classlink.entity.ai;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import me.thirannikesh.classlink.entity.TenantEntity;

/** One AI request. What was asked is not kept. */
@Getter
@Setter
@Entity
@Table(name = "ai_usage")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiUsage extends TenantEntity {

	@Column(nullable = false, updatable = false)
	private long userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, columnDefinition = "varchar(30)")
	private AiFeature feature;

	@Column(nullable = false)
	private int tokensIn;

	@Column(nullable = false)
	private int tokensOut;

	/** Null while the request runs. */
	private Instant finishedAt;

	public AiUsage(long userId, AiFeature feature) {
		this.userId = userId;
		this.feature = feature;
	}
}
