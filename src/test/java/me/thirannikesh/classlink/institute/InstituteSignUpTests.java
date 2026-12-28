package me.thirannikesh.classlink.institute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Outcome;
import me.thirannikesh.classlink.integration.sms.SmsProvider.Result;
import me.thirannikesh.classlink.service.notification.SmsService;

class InstituteSignUpTests extends IntegrationTest {

	private static final String EMAIL = "owner@example.com";

	@Autowired
	private SmsService sms;

	private String code;
	private String mobile;

	@BeforeEach
	void prepare() {
		code = randomCode();
		mobile = randomMobile();
		when(smsProvider.send(any(), any())).thenReturn(new Result(Outcome.SENT, "ref", null));
	}

	@Test
	void fromApplicationToFirstLogin() throws Exception {
		apply(requestCode()).andExpect(status().isCreated());
		Institute institute = institutes.findByCode(code).orElseThrow();
		assertThat(institute.getStatus()).isEqualTo(InstituteStatus.PENDING);
		assertThat(count("grade_boundary", institute)).isEqualTo(5);
		assertThat(count("institute_setting", institute)).isEqualTo(1);

		String admin = platformAdminToken();
		mvc.perform(as(admin, get("/api/v1/platform/institutes/" + institute.getId())))
				.andExpect(status().isOk()).andExpect(jsonPath("$.ownerMobile").value(mobile));
		mvc.perform(as(admin, post("/api/v1/platform/institutes/" + institute.getId() + "/approve")))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
		assertThat(count("audit_log", institute)).isEqualTo(1);
		sms.sendWaiting();
		assertThat(lastSms()).contains("http://" + code + ".localhost:5173/set-password");

		mvc.perform(json(post("/api/v1/auth/codes"), """
				{"instituteCode": "%s", "username": "%s"}""".formatted(code, EMAIL)))
				.andExpect(status().isNoContent());
		sms.sendWaiting();
		String passwordCode = codeIn(lastSms());
		setPassword(passwordCode).andExpect(status().isNoContent());
		setPassword(passwordCode).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_CODE"));
		login().andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("OWNER"));
	}

	@Test
	void aPendingInstituteCannotLogIn() throws Exception {
		apply(requestCode()).andExpect(status().isCreated());

		login().andExpect(status().isUnauthorized());
	}

	@Test
	void aWrongCodeIsRefusedAndFiveWrongTriesUseItUp() throws Exception {
		String right = requestCode();
		String wrong = right.equals("000000") ? "111111" : "000000";
		for (int i = 0; i < 5; i++) {
			apply(wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CODE"));
		}
		apply(right).andExpect(status().isBadRequest());
		assertThat(institutes.existsByCode(code)).isFalse();
	}

	@Test
	void codesCannotBeRequestedRepeatedly() throws Exception {
		requestCode();

		mvc.perform(json(post("/api/v1/institute-applications/codes"), "{\"mobile\": \"%s\"}".formatted(mobile)))
				.andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
	}

	@Test
	void anInstituteCodeCanBeUsedOnlyOnce() throws Exception {
		code = newInstitute().getCode();

		apply(requestCode()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INSTITUTE_CODE_TAKEN"));
	}

	@Test
	void namesNeededBySystemAddressesCannotBeInstituteCodes() throws Exception {
		code = "admin";

		apply(requestCode()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INSTITUTE_CODE_TAKEN"));
	}

	@Test
	void askingForACodeDoesNotRevealWhetherTheAccountExists() throws Exception {
		mvc.perform(json(post("/api/v1/auth/codes"), """
				{"instituteCode": "nosuch", "username": "nobody@example.com"}"""))
				.andExpect(status().isNoContent());
	}

	@Test
	void suspendingAndReactivatingControlsAccess() throws Exception {
		Institute institute = newInstitute();
		String owner = tokenFor(institute, Role.OWNER);
		String admin = platformAdminToken();
		String path = "/api/v1/platform/institutes/" + institute.getId();

		mvc.perform(json(as(admin, post(path + "/suspend")), "{\"reason\": \"\"}")).andExpect(status().isBadRequest());
		mvc.perform(json(as(admin, post(path + "/suspend")), "{\"reason\": \"Unpaid\"}")).andExpect(status().isOk());
		mvc.perform(as(owner, get("/api/v1/auth/me"))).andExpect(status().isUnauthorized());
		mvc.perform(as(admin, post(path + "/reactivate"))).andExpect(status().isOk());
		mvc.perform(as(owner, get("/api/v1/auth/me"))).andExpect(status().isOk());
		mvc.perform(as(admin, post(path + "/approve"))).andExpect(status().isConflict());
		mvc.perform(json(as(admin, put(path + "/limits")), "{\"smsLimit\": 50, \"aiLimit\": 10}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.smsLimit").value(50));
	}

	@Test
	void onlyPlatformAdminsCanUseThePlatformEndpoints() throws Exception {
		Institute institute = newInstitute();
		for (Role role : new Role[] { Role.OWNER, Role.OFFICE, Role.TEACHER, Role.STUDENT, Role.PARENT }) {
			mvc.perform(as(tokenFor(institute, role), get("/api/v1/platform/institutes")))
					.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
		}
		mvc.perform(as(platformAdminToken(), get("/api/v1/platform/institutes").param("search", institute.getCode())))
				.andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
	}

	private String requestCode() throws Exception {
		mvc.perform(json(post("/api/v1/institute-applications/codes"), "{\"mobile\": \"%s\"}".formatted(mobile)))
				.andExpect(status().isNoContent());
		return codeIn(lastSms());
	}

	private ResultActions apply(String verificationCode) throws Exception {
		return mvc.perform(json(post("/api/v1/institute-applications"), """
				{"name": "Sipwin Institute", "code": "%s", "address": "Galle Road, Colombo",
				 "contactPhone": "011 234 5678", "ownerName": "Kamal Perera", "ownerMobile": "%s",
				 "ownerEmail": "%s", "language": "EN", "verificationCode": "%s"}"""
				.formatted(code, mobile, EMAIL, verificationCode)));
	}

	private ResultActions setPassword(String passwordCode) throws Exception {
		return mvc.perform(json(post("/api/v1/auth/password"), """
				{"instituteCode": "%s", "username": "%s", "code": "%s", "newPassword": "%s"}"""
				.formatted(code, EMAIL, passwordCode, PASSWORD)));
	}

	private ResultActions login() throws Exception {
		return mvc.perform(json(post("/api/v1/auth/login"), """
				{"instituteCode": "%s", "username": "%s", "password": "%s"}""".formatted(code, EMAIL, PASSWORD)));
	}

	private String lastSms() {
		ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		verify(smsProvider, atLeastOnce()).send(eq(mobile), text.capture());
		return text.getValue();
	}

	private static String codeIn(String text) {
		Matcher matcher = Pattern.compile("\\b\\d{6}\\b").matcher(text);
		assertThat(matcher.find()).isTrue();
		return matcher.group();
	}

	private int count(String table, Institute institute) {
		return jdbc.queryForObject("select count(*) from " + table + " where institute_id = ?", Integer.class,
				institute.getId());
	}
}
