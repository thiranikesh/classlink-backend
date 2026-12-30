package me.thirannikesh.classlink.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Outcome;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Result;
import me.thirannikesh.classlink.service.notification.SmsService;

/** Logins of students and parents (ACC-1, ACC-2, ACC-4 and ACC-6). */
class StudentLoginTests extends IntegrationTest {

	@Autowired
	private SmsService sms;

	private Institute institute;
	private String office;
	private String mother;
	private String studentMobile;

	@BeforeEach
	void prepare() {
		institute = newInstitute();
		office = tokenFor(institute, Role.OFFICE);
		mother = randomMobile();
		studentMobile = randomMobile();
		when(smsProvider.send(any(), any())).thenReturn(new Result(Outcome.SENT, "ref", null));
	}

	@Test
	void registeringAStudentLetsThemAndTheirParentLogIn() throws Exception {
		String student = register("Nimal", studentMobile, parent(null, mother, true));
		String studentNo = JsonPath.read(student, "$.studentNo");
		assertThat((boolean) JsonPath.read(student, "$.passwordSet")).isFalse();
		String link = "http://" + institute.getCode() + ".localhost:5173/set-password";
		assertThat(lastSms(studentMobile)).contains(studentNo, link);
		assertThat(lastSms(mother)).contains(local(mother), link);
		assertThat(audited("ACCOUNT_CREATED")).isEqualTo(2);

		choosePassword(studentNo, studentMobile);
		choosePassword(local(mother), mother);
		login(studentNo).andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("STUDENT"));
		login(studentNo.toLowerCase()).andExpect(status().isOk());
		login(local(mother)).andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("PARENT"));
		mvc.perform(as(office, get("/api/v1/students/" + id(student)))).andExpect(jsonPath("$.passwordSet").value(true))
				.andExpect(jsonPath("$.parents[0].passwordSet").value(true));
	}

	@Test
	void aStudentWithoutAPhoneIsReachedThroughThePrimaryParent() throws Exception {
		String father = randomMobile();
		String nimal = register("Nimal", null, parent(null, father, false) + "," + parent(null, mother, true));
		String sunil = register("Sunil", null, parent(null, mother, true));
		choosePassword(JsonPath.read(nimal, "$.studentNo"), mother);

		// A new number for the mother also reaches the other child, whose record was not opened.
		String newMobile = randomMobile();
		int motherId = JsonPath.read(sunil, "$.parents[0].id");
		update(id(sunil), 0, null, parent(motherId, newMobile, true), "ACTIVE").andExpect(status().isOk());
		assertThat(mobileOf(nimal)).isEqualTo(newMobile);
		assertThat(mobileOf(sunil)).isEqualTo(newMobile);
	}

	@Test
	void aParentOfTwoChildrenHasOneLoginAndOneMessage() throws Exception {
		register("Nimal", studentMobile, parent(null, mother, true));
		register("Sunil", randomMobile(), parent(null, mother, true));

		assertThat(jdbc.queryForObject("select count(*) from user_account where institute_id = ? and role = 'PARENT'",
				Integer.class, institute.getId())).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from sms_message where institute_id = ? and recipient = ?",
				Integer.class, institute.getId(), mother)).isEqualTo(1);
	}

	@Test
	void leavingEndsTheLoginsAtOnceAndReturningRestoresThem() throws Exception {
		String nimal = register("Nimal", studentMobile, parent(null, mother, true));
		String sunil = register("Sunil", null, parent(null, mother, true));
		String studentNo = JsonPath.read(nimal, "$.studentNo");
		String linked = parent(JsonPath.read(nimal, "$.parents[0].id"), mother, true);
		choosePassword(studentNo, studentMobile);
		choosePassword(mother, mother);
		String studentToken = token(studentNo);
		String parentToken = token(mother);

		update(id(nimal), 0, studentMobile, linked, "INACTIVE").andExpect(status().isOk());
		me(studentToken).andExpect(status().isUnauthorized());
		login(studentNo).andExpect(status().isUnauthorized());
		me(parentToken).andExpect(status().isOk());

		// The parent's login ends only when no child is left.
		update(id(sunil), 0, null, linked, "INACTIVE").andExpect(status().isOk());
		me(parentToken).andExpect(status().isUnauthorized());
		login(mother).andExpect(status().isUnauthorized());
		assertThat(audited("ACCOUNT_DEACTIVATED")).isEqualTo(3);

		update(id(nimal), 1, studentMobile, linked, "ACTIVE").andExpect(status().isOk());
		me(studentToken).andExpect(status().isUnauthorized());
		login(studentNo).andExpect(status().isOk());
		login(mother).andExpect(status().isOk());
		assertThat(audited("ACCOUNT_REACTIVATED")).isEqualTo(2);
	}

	@Test
	void aParentWhoIsRemovedCanNoLongerLogIn() throws Exception {
		String student = register("Nimal", studentMobile, parent(null, mother, true));
		choosePassword(mother, mother);
		String token = token(mother);

		update(id(student), 0, studentMobile, parent(null, randomMobile(), true), "ACTIVE").andExpect(status().isOk());
		me(token).andExpect(status().isUnauthorized());
		login(mother).andExpect(status().isUnauthorized());
	}

	@Test
	void aNewMobileBecomesTheParentsUsername() throws Exception {
		String student = register("Nimal", studentMobile, parent(null, mother, true));
		choosePassword(mother, mother);
		String token = token(mother);
		String newMobile = randomMobile();

		update(id(student), 0, studentMobile, parent(JsonPath.read(student, "$.parents[0].id"), newMobile, true),
				"ACTIVE").andExpect(status().isOk());
		me(token).andExpect(status().isUnauthorized());
		login(mother).andExpect(status().isUnauthorized());
		login(newMobile).andExpect(status().isOk());
	}

	@Test
	void replacingAParentDoesNotPassOnTheOldPassword() throws Exception {
		String student = register("Nimal", studentMobile, parent(null, mother, true));
		choosePassword(mother, mother);
		String father = randomMobile();

		update(id(student), 0, studentMobile, parent(JsonPath.read(student, "$.parents[0].id"), father, true)
				.replace("Kamala Perera", "Sunil Perera"), "ACTIVE").andExpect(status().isOk())
				.andExpect(jsonPath("$.parents[0].passwordSet").value(false));
		login(father).andExpect(status().isUnauthorized());
		sms.sendWaiting();
		assertThat(lastSms(father)).contains(local(father), "/set-password");
	}

	@Test
	void childrenLeavingAtTheSameMomentEndTheParentsLogin() throws Exception {
		for (int round = 0; round < 5; round++) {
			mother = randomMobile();
			String nimal = register("Nimal" + round, null, parent(null, mother, true));
			String sunil = register("Sunil" + round, null, parent(null, mother, true));
			String linked = parent(JsonPath.read(nimal, "$.parents[0].id"), mother, true);
			List<Integer> results = List.of(id(nimal), id(sunil)).parallelStream().map(id -> {
				try {
					return update(id, 0, null, linked, "INACTIVE").andReturn().getResponse().getStatus();
				} catch (Exception ex) {
					throw new IllegalStateException(ex);
				}
			}).toList();

			assertThat(results).containsOnly(200);
			assertThat(jdbc.queryForObject("select status from user_account where institute_id = ? and username = ?",
					String.class, institute.getId(), mother)).isEqualTo("INACTIVE");
		}
	}

	@Test
	void theSamePeopleHaveSeparateLoginsInAnotherInstitute() throws Exception {
		String student = register("Nimal", studentMobile, parent(null, mother, true));
		choosePassword(mother, mother);
		Institute first = institute;
		String firstOffice = office;

		institute = newInstitute();
		office = tokenFor(institute, Role.OFFICE);
		String other = register("Nimal", studentMobile, parent(null, mother, true));
		login(mother).andExpect(status().isUnauthorized());
		update(id(other), 0, studentMobile, parent(JsonPath.read(other, "$.parents[0].id"), mother, true), "INACTIVE")
				.andExpect(status().isOk());
		update(id(student), 0, studentMobile, parent(null, mother, true), "INACTIVE").andExpect(status().isNotFound());

		institute = first;
		office = firstOffice;
		login(mother).andExpect(status().isOk());
		login(JsonPath.read(other, "$.studentNo")).andExpect(status().isUnauthorized());
	}

	/** Also covers people registered before logins existed, when the test database holds any. */
	@Test
	void everyoneHasALoginThatMatchesTheirRecord() throws Exception {
		register("Nimal", null, parent(null, mother, true));

		for (String table : List.of("student", "parent")) {
			assertThat(jdbc.queryForObject("select count(*) from " + table + " where user_id is null", Integer.class))
					.isZero();
		}
		assertThat(jdbc.queryForObject("""
				select count(*) from student s join user_account u on u.id = s.user_id
				where u.institute_id <> s.institute_id or u.role <> 'STUDENT' or u.status <> s.status
				or u.username <> lower(s.student_no) or (s.mobile is not null and u.mobile <> s.mobile)""",
				Integer.class)).isZero();
		assertThat(jdbc.queryForObject("""
				select count(*) from parent p join user_account u on u.id = p.user_id
				where u.institute_id <> p.institute_id or u.role <> 'PARENT' or u.username <> p.mobile
				or (u.status = 'ACTIVE') <> exists (select 1 from student_parent l join student s on s.id = l.student_id
					where l.parent_id = p.id and s.status = 'ACTIVE')""", Integer.class)).isZero();
	}

	private String register(String name, String mobile, String parents) throws Exception {
		String student = mvc.perform(json(as(office, post("/api/v1/students")), body(name, mobile, parents,
				"\"language\": \"EN\", \"consentGiven\": true, \"allowDuplicate\": false")))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		// Sent now, so that a code requested later is the last message.
		sms.sendWaiting();
		return student;
	}

	private ResultActions update(int id, int version, String mobile, String parents, String status) throws Exception {
		return mvc.perform(json(as(office, patch("/api/v1/students/" + id)), body("Nimal", mobile, parents,
				"\"version\": %d, \"status\": \"%s\"".formatted(version, status))));
	}

	private void choosePassword(String username, String sentTo) throws Exception {
		mvc.perform(json(post("/api/v1/auth/codes"), """
				{"instituteCode": "%s", "username": "%s"}""".formatted(institute.getCode(), username)))
				.andExpect(status().isNoContent());
		sms.sendWaiting();
		Matcher code = Pattern.compile("code is (\\d{6})").matcher(lastSms(sentTo));
		assertThat(code.find()).isTrue();
		mvc.perform(json(post("/api/v1/auth/password"), """
				{"instituteCode": "%s", "username": "%s", "code": "%s", "newPassword": "%s"}"""
				.formatted(institute.getCode(), username, code.group(1), PASSWORD))).andExpect(status().isNoContent());
	}

	private ResultActions login(String username) throws Exception {
		return mvc.perform(json(post("/api/v1/auth/login"), """
				{"instituteCode": "%s", "username": "%s", "password": "%s"}"""
				.formatted(institute.getCode(), username, PASSWORD)));
	}

	private String token(String username) throws Exception {
		return JsonPath.read(login(username).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString(), "$.accessToken");
	}

	private ResultActions me(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/auth/me")));
	}

	private String lastSms(String mobile) {
		ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		verify(smsProvider, atLeastOnce()).send(eq(mobile), text.capture());
		return text.getValue();
	}

	private String mobileOf(String student) {
		return jdbc.queryForObject("select u.mobile from user_account u join student s on s.user_id = u.id where s.id = ?",
				String.class, id(student));
	}

	private int audited(String action) {
		return jdbc.queryForObject("select count(*) from audit_log where institute_id = ? and action = ?",
				Integer.class, institute.getId(), action);
	}

	private static int id(String student) {
		return JsonPath.read(student, "$.id");
	}

	private static String local(String mobile) {
		return mobile.replace("+94", "0");
	}

	private static String body(String name, String mobile, String parents, String more) {
		return """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": %s, "parents": [%s], %s}"""
				.formatted(name, mobile == null ? null : '"' + mobile + '"', parents, more);
	}

	private static String parent(Integer id, String mobile, boolean primary) {
		return """
				{"id": %s, "fullName": "Kamala Perera", "mobile": "%s", "relationship": "MOTHER", "primary": %b,
				 "language": "EN"}""".formatted(id, mobile, primary);
	}
}
