package me.thirannikesh.classlink.repository.account;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.account.PlatformAdmin;

public interface PlatformAdminRepository extends JpaRepository<PlatformAdmin, Long> {

	/** Locked, so that simultaneous wrong passwords are all counted. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from PlatformAdmin a where a.email = :email")
	Optional<PlatformAdmin> findForLogin(String email);
}
