package me.thirannikesh.classlink.institute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.config.DemoInstitute;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.repository.student.StudentRepository;
import me.thirannikesh.classlink.service.demo.DemoInstituteService;
import me.thirannikesh.classlink.service.impl.attendance.DoorLocks;
import me.thirannikesh.classlink.tenant.TenantContext;

class DemoInstituteTests extends IntegrationTest {

	@Autowired
	private DemoInstituteService demo;
	@Autowired
	private ApplicationContext context;
	@Autowired
	private StudentRepository students;
	@Autowired
	private DoorLocks locks;
	@Autowired
	private TransactionTemplate transaction;

	@Test
	void isOffUnlessTurnedOnAndNeverSendsRealSms() {
		assertThat(context.getBeansOfType(DemoInstitute.class)).isEmpty();

		DemoInstituteService service = mock();
		InstituteAddresses addresses = new InstituteAddresses("http://localhost:5173");
		assertThatThrownBy(() -> new DemoInstitute(service, smsProvider, addresses, PASSWORD))
				.hasMessageContaining("SMS_PROVIDER");
		when(smsProvider.isTestOnly()).thenReturn(true);
		assertThatThrownBy(() -> new DemoInstitute(service, smsProvider, addresses, "short"))
				.hasMessageContaining("DEMO_PASSWORD");
		assertThatThrownBy(() -> new DemoInstitute(service, smsProvider, addresses, "අ".repeat(30)))
				.hasMessageContaining("DEMO_PASSWORD");
		verifyNoInteractions(service);
		new DemoInstitute(service, smsProvider, addresses, PASSWORD).run(null);
		verify(service).createIfMissing(eq("demo"), any());
	}

	@Test
	void everyoneCanLogInAndHasSomethingToSee() throws Exception {
		long before = countStudents();
		String code = randomCode();
		assertThat(demo.createIfMissing(code, PASSWORD)).isTrue();
		assertThat(demo.createIfMissing(code, "Another-password-1")).isFalse();
		assertThat(countStudents()).isEqualTo(before + 8);
		assertThat(institutes.findByCode(code).orElseThrow().getStatus()).isEqualTo(InstituteStatus.ACTIVE);

		String month = YearMonth.now(ZoneId.of("Asia/Colombo")).toString();
		String owner = logIn(code, "owner@demo.example");
		for (String list : List.of("/students", "/classes", "/halls", "/staff", "/audit-log", "/sms", "/payments",
				"/conversations", "/fee-records?month=" + month)) {
			hasItems(owner, list);
		}
		String office = logIn(code, "office@demo.example");
		hasItems(office, "/sms");
		String teacher = logIn(code, "teacher@demo.example");
		hasItems(teacher, "/conversations");
		String classes = mvc.perform(as(teacher, get("/api/v1/me/classes"))).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString();
		List<Integer> maths = JsonPath.read(classes, "$[?(@.name == 'Maths Grade 10')].id");
		mvc.perform(as(teacher, get("/api/v1/classes/" + maths.get(0) + "/progress"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.students[0].fullName", is("Nethmi Wickramasinghe")))
				.andExpect(jsonPath("$.students[1].fullName", is("Ruwan Fernando")));

		for (int number = 1; number <= 3; number++) {
			String student = logIn(code, code.toUpperCase() + "-0000" + number);
			hasItems(student, "/me/results");
			hasItems(student, "/me/fees");
			hasItems(student, "/me/tests");
			hasItems(student, "/me/payments");
		}
		String parent = logIn(code, "070 000 0001");
		mvc.perform(as(parent, get("/api/v1/me/children"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.length()", is(2)));
		hasItems(parent, "/conversations");
		logIn(code, "0700000002");
	}

	@Test
	void onlyTheStudentWithALateFeeIsLockedOut() {
		String code = randomCode();
		demo.createIfMissing(code, PASSWORD);
		Institute institute = institutes.findByCode(code).orElseThrow();
		List<String> locked = TenantContext.callAs(institute.getId(), () -> transaction.execute(status -> students
				.findAll().stream().filter(student -> locks.find(student, null).isPresent())
				.map(student -> student.getFullName()).toList()));
		// From the 18th, the student who paid only a part of this month's fee is late too.
		int day = LocalDate.now(ZoneId.of("Asia/Colombo")).getDayOfMonth();
		assertThat(locked).isEqualTo(day <= 17 ? List.of("Dilini Perera")
				: List.of("Dilini Perera", "Nethmi Wickramasinghe"));
	}

	private long countStudents() {
		return Optional.ofNullable(jdbc.queryForObject("select count(*) from student", Long.class)).orElseThrow();
	}

	private void hasItems(String token, String path) throws Exception {
		mvc.perform(as(token, get("/api/v1" + path))).andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()", not(0)));
	}

	private String logIn(String code, String username) throws Exception {
		String answer = mvc.perform(json(post("/api/v1/auth/login"),
				"{\"instituteCode\":\"%s\",\"username\":\"%s\",\"password\":\"%s\"}".formatted(code, username, PASSWORD)))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(answer, "$.accessToken");
	}
}
