package me.thirannikesh.classlink.repository.account;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.account.CodePurpose;
import me.thirannikesh.classlink.entity.account.OneTimeCode;

public interface OneTimeCodeRepository extends JpaRepository<OneTimeCode, Long> {

	/** The user ID is null for people applying for an institute. Newest first. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select c from OneTimeCode c
			where c.mobile = :mobile and c.purpose = :purpose and c.createdAt > :since
			and ((:userId is null and c.userId is null) or c.userId = :userId)
			order by c.id desc""")
	List<OneTimeCode> findRecent(String mobile, CodePurpose purpose, Long userId, Instant since, Limit limit);
}
