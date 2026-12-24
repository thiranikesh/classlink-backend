package me.thirannikesh.classlink.repository.account;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import me.thirannikesh.classlink.entity.account.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

	Optional<UserAccount> findByUsername(String username);

	boolean existsByUsername(String username);
}
