package me.thirannikesh.classlink.service.impl.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.service.demo.DemoInstituteService;

class DemoCleanUpTests extends IntegrationTest {

	@Autowired
	private DemoInstituteService demo;
	@Autowired
	private PasswordEncoder passwords;
	@Autowired
	private TransactionTemplate transaction;

	@Test
	void aFailedOrStoppedStartCanBeRepeated() {
		String code = randomCode();
		DemoData broken = mock();
		doThrow(new IllegalStateException("broken")).when(broken).fill(any(), any());
		assertThatThrownBy(() -> new DemoInstituteServiceImpl(institutes, users, broken, passwords, transaction, 10, 10)
				.createIfMissing(code, PASSWORD)).hasMessage("broken");
		assertThat(institutes.existsByCode(code)).isFalse();

		// As if the server had stopped before the accounts were saved.
		Institute unfinished = new Institute();
		unfinished.setCode(code);
		unfinished.setName("Demo Institute");
		unfinished.setAddress("Colombo");
		unfinished.setContactPhone("+94112345678");
		institutes.saveAndFlush(unfinished);
		assertThat(demo.createIfMissing(code, PASSWORD)).isTrue();
		assertThat(institutes.findByCode(code).orElseThrow().getStatus()).isEqualTo(InstituteStatus.ACTIVE);
	}

	@Test
	void anotherInstituteStaysAsItWas() {
		String first = randomCode();
		demo.createIfMissing(first, PASSWORD);
		List<Map<String, Object>> before = timesOf(first);
		demo.createIfMissing(randomCode(), PASSWORD);
		assertThat(before).isNotEmpty();
		assertThat(timesOf(first)).isEqualTo(before);
	}

	private List<Map<String, Object>> timesOf(String code) {
		long id = institutes.findByCode(code).orElseThrow().getId();
		return jdbc.queryForList("""
				select 'payment' kind, id, created_at from payment where institute_id = ?
				union all select 'sms', id, created_at from sms_message where institute_id = ? order by kind, id""", id, id);
	}
}
