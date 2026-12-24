package me.thirannikesh.classlink.repository.account;

import java.util.Collection;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

	Optional<UserAccount> findByUsername(String username);

	boolean existsByUsername(String username);

	Optional<UserAccount> findFirstByRoleOrderById(Role role);

	@Query("""
			select u from UserAccount u
			where u.role in :roles
			and (:search is null or u.fullName like concat('%', :search, '%')
				or u.username like concat('%', :search, '%') or u.mobile like concat('%', :search, '%'))""")
	Page<UserAccount> search(Collection<Role> roles, String search, Pageable pageable);

	/** Locked, so that simultaneous wrong passwords are all counted. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from UserAccount u where u.username = :username")
	Optional<UserAccount> findForLogin(String username);
}
