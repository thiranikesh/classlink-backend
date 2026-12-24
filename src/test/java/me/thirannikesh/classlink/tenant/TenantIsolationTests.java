package me.thirannikesh.classlink.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;

class TenantIsolationTests extends IntegrationTest {

	private static final String USERNAME = "kamal@example.com";

	private Institute instituteA;
	private Institute instituteB;

	@BeforeEach
	void createInstitutes() {
		instituteA = newInstitute();
		instituteB = newInstitute();
	}

	@Test
	void recordsAreSavedUnderTheCurrentInstitute() {
		assertThat(newUser(instituteA, Role.OFFICE, USERNAME).getInstituteId()).isEqualTo(instituteA.getId());
	}

	@Test
	void anotherInstituteCannotReadARecord() {
		long id = newUser(instituteA, Role.OFFICE, USERNAME).getId();

		TenantContext.runAs(instituteB.getId(), () -> {
			assertThat(users.findById(id)).isEmpty();
			assertThat(users.findByUsername(USERNAME)).isEmpty();
			assertThat(users.findAll()).isEmpty();
			assertThat(users.count()).isZero();
		});
	}

	@Test
	void anotherInstituteCannotDeleteARecord() {
		long id = newUser(instituteA, Role.OFFICE, USERNAME).getId();

		TenantContext.runAs(instituteB.getId(), () -> {
			users.deleteById(id);
			users.deleteAllInBatch();
		});

		TenantContext.runAs(instituteA.getId(), () -> assertThat(users.findById(id)).isPresent());
	}

	@Test
	void twoInstitutesMayUseTheSameUsername() {
		newUser(instituteA, Role.OFFICE, USERNAME);

		assertThat(newUser(instituteB, Role.OFFICE, USERNAME).getId()).isNotNull();
	}

	@Test
	void withoutAnInstituteNothingIsReadOrSaved() {
		newUser(instituteA, Role.OFFICE, USERNAME);
		UserAccount user = new UserAccount();
		user.setUsername("nimal@example.com");
		user.setFullName("Nimal");
		user.setRole(Role.OFFICE);

		assertThat(users.findAll()).isEmpty();
		assertThatThrownBy(() -> users.saveAndFlush(user)).isInstanceOf(DataIntegrityViolationException.class);
	}
}
