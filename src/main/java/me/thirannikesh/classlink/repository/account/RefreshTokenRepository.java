package me.thirannikesh.classlink.repository.account;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.account.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	/** Read without a lock, only to learn which institute the token belongs to. */
	Optional<RefreshToken> findByTokenHash(String tokenHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
	Optional<RefreshToken> findForUse(String tokenHash);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update RefreshToken t set t.revokedAt = :now where t.loginGroup = :loginGroup and t.revokedAt is null")
	void revokeLoginGroup(String loginGroup, Instant now);

	/** Loaded records stay attached, so callers can go on changing them. */
	@Modifying(flushAutomatically = true)
	@Query("""
			update RefreshToken t set t.revokedAt = :now
			where t.instituteId = :instituteId and t.userId = :userId and t.revokedAt is null""")
	void revokeAllForUser(long instituteId, long userId, Instant now);
}
