package me.thirannikesh.classlink.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;

@SpringBootTest
@ActiveProfiles("test")
class TenantIsolationTests {

	@Autowired
	private InstituteRepository institutes;

	@Autowired
	private UserAccountRepository users;

	private long instituteA;
	private long instituteB;

	@BeforeEach
	void createInstitutes() {
		instituteA = newInstitute();
		instituteB = newInstitute();
	}

	@Test
	void recordsAreSavedUnderTheCurrentInstitute() {
		UserAccount saved = saveUser(instituteA, "kamal@example.com");

		assertThat(saved.getInstituteId()).isEqualTo(instituteA);
	}

	@Test
	void anotherInstituteCannotReadARecord() {
		long id = saveUser(instituteA, "kamal@example.com").getId();

		TenantContext.runAs(instituteB, () -> {
			assertThat(users.findById(id)).isEmpty();
			assertThat(users.findByUsername("kamal@example.com")).isEmpty();
			assertThat(users.findAll()).isEmpty();
			assertThat(users.count()).isZero();
		});
	}

	@Test
	void anotherInstituteCannotDeleteARecord() {
		long id = saveUser(instituteA, "kamal@example.com").getId();

		TenantContext.runAs(instituteB, () -> {
			users.deleteById(id);
			users.deleteAllInBatch();
		});

		TenantContext.runAs(instituteA, () -> assertThat(users.findById(id)).isPresent());
	}

	@Test
	void twoInstitutesMayUseTheSameUsername() {
		saveUser(instituteA, "kamal@example.com");

		assertThat(saveUser(instituteB, "kamal@example.com").getId()).isNotNull();
	}

	@Test
	void withoutAnInstituteNothingIsReadOrSaved() {
		saveUser(instituteA, "kamal@example.com");

		assertThat(users.findAll()).isEmpty();
		assertThatThrownBy(() -> users.saveAndFlush(newUser("nimal@example.com")))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private UserAccount saveUser(long instituteId, String username) {
		return TenantContext.callAs(instituteId, () -> users.saveAndFlush(newUser(username)));
	}

	private static UserAccount newUser(String username) {
		UserAccount user = new UserAccount();
		user.setUsername(username);
		user.setFullName("Test User");
		user.setRole(Role.OFFICE);
		return user;
	}

	private long newInstitute() {
		Institute institute = new Institute();
		institute.setCode("t" + UUID.randomUUID().toString().substring(0, 12));
		institute.setName("Test Institute");
		institute.setAddress("Colombo");
		institute.setContactPhone("+94112345678");
		return institutes.saveAndFlush(institute).getId();
	}
}
