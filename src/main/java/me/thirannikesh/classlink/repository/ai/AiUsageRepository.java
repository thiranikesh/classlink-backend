package me.thirannikesh.classlink.repository.ai;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import me.thirannikesh.classlink.entity.ai.AiFeature;
import me.thirannikesh.classlink.entity.ai.AiUsage;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {

	/** Answered requests since the given moment, and those still running. */
	@Query("""
			select count(u) from AiUsage u
			where u.createdAt >= :from and (u.finishedAt is not null or u.createdAt > :runningSince)""")
	long countSince(Instant from, Instant runningSince);

	/** Requests of one user that were answered. */
	@Query("""
			select count(u) from AiUsage u where u.userId = :userId and u.feature = :feature
			and u.finishedAt is not null and u.createdAt >= :from""")
	long countFinishedSince(long userId, AiFeature feature, Instant from);
}
