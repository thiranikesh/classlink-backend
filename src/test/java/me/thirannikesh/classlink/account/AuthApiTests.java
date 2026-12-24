package me.thirannikesh.classlink.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.tenant.TenantContext;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiTests {

	private static final String ORIGIN = "http://localhost:5173";
	private static final String USERNAME = "office@example.com";
	private static final String PASSWORD = "Correct-horse-1";

	@Autowired
	private MockMvc mvc;
	@Autowired
	private InstituteRepository institutes;
	@Autowired
	private UserAccountRepository users;
	@Autowired
	private PasswordEncoder passwords;
	@Autowired
	private JdbcTemplate jdbc;

	private Institute institute;
	private long userId;

	@BeforeEach
	void createAccount() {
		institute = new Institute();
		institute.setCode("t" + UUID.randomUUID().toString().substring(0, 12));
		institute.setName("Test Institute");
		institute.setAddress("Colombo");
		institute.setContactPhone("+94112345678");
		institute.setStatus(InstituteStatus.ACTIVE);
		institute = institutes.saveAndFlush(institute);
		userId = TenantContext.callAs(institute.getId(), () -> {
			UserAccount user = new UserAccount();
			user.setUsername(USERNAME);
			user.setFullName("Office User");
			user.setRole(Role.OFFICE);
			user.setPasswordHash(passwords.encode(PASSWORD));
			return users.saveAndFlush(user).getId();
		});
	}

	@Test
	void loginGivesAWorkingTokenAndAProtectedCookie() throws Exception {
		MvcResult result = login(PASSWORD).andExpect(status().isOk())
				.andExpect(jsonPath("$.user.role").value("OFFICE"))
				.andExpect(jsonPath("$.user.instituteCode").value(institute.getCode()))
				.andExpect(cookie().httpOnly("classlink_refresh", true))
				.andExpect(cookie().secure("classlink_refresh", true))
				.andReturn();

		assertThat(result.getResponse().getHeader("Set-Cookie")).contains("SameSite=Strict");
		assertThat(result.getResponse().getContentAsString()).doesNotContain(refreshCookie(result).getValue());
		me(accessToken(result)).andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Office User"));
	}

	@Test
	void missingOrInvalidTokenIsRefusedInTheStandardFormat() throws Exception {
		mvc.perform(get("/api/v1/auth/me").header("Origin", ORIGIN)).andExpect(status().isUnauthorized())
				.andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
				.andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"))
				.andExpect(jsonPath("$.reference").exists());
		me("not-a-token").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
	}

	@Test
	void fiveWrongPasswordsLockTheAccount() throws Exception {
		for (int i = 0; i < 5; i++) {
			login("wrong").andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
		}
		login(PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
	}

	@Test
	void anotherInstituteCodeCannotBeUsedToLogIn() throws Exception {
		Institute other = new Institute();
		other.setCode("t" + UUID.randomUUID().toString().substring(0, 12));
		other.setName("Other");
		other.setAddress("Kandy");
		other.setContactPhone("+94812345678");
		other.setStatus(InstituteStatus.ACTIVE);
		institutes.saveAndFlush(other);

		login(other.getCode(), PASSWORD).andExpect(status().isUnauthorized());
	}

	@Test
	void deactivatingAUserStopsTheirTokenAtOnce() throws Exception {
		MvcResult login = login(PASSWORD).andReturn();
		changeUser(user -> user.setStatus(AccountStatus.INACTIVE));

		me(accessToken(login)).andExpect(status().isUnauthorized());
		refresh(refreshCookie(login)).andExpect(status().isUnauthorized());
	}

	@Test
	void raisingTheTokenVersionStopsOldTokens() throws Exception {
		MvcResult login = login(PASSWORD).andReturn();
		changeUser(user -> user.setTokenVersion(user.getTokenVersion() + 1));

		me(accessToken(login)).andExpect(status().isUnauthorized());
	}

	@Test
	void suspendingTheInstituteStopsItsUsers() throws Exception {
		MvcResult login = login(PASSWORD).andReturn();
		institute.setStatus(InstituteStatus.SUSPENDED);
		institutes.saveAndFlush(institute);

		me(accessToken(login)).andExpect(status().isUnauthorized());
		login(PASSWORD).andExpect(status().isUnauthorized());
	}

	@Test
	void reusingAnOldRefreshTokenEndsTheWholeLogin() throws Exception {
		Cookie first = refreshCookie(login(PASSWORD).andReturn());
		Cookie second = refreshCookie(refresh(first).andExpect(status().isOk()).andReturn());
		assertThat(second.getValue()).isNotEqualTo(first.getValue());

		// Within a few seconds the old token still works, for a second browser tab.
		refresh(first).andExpect(status().isOk());

		jdbc.update("update refresh_token set used_at = used_at - interval 1 minute where user_id = ? "
				+ "and used_at is not null", userId);
		refresh(first).andExpect(status().isUnauthorized());
		refresh(second).andExpect(status().isUnauthorized());
	}

	@Test
	void logoutEndsTheLogin() throws Exception {
		Cookie cookie = refreshCookie(login(PASSWORD).andReturn());

		mvc.perform(post("/api/v1/auth/logout").cookie(cookie).header("Origin", ORIGIN))
				.andExpect(status().isNoContent()).andExpect(cookie().maxAge("classlink_refresh", 0));
		refresh(cookie).andExpect(status().isUnauthorized());
	}

	@Test
	void refreshNeedsAKnownOrigin() throws Exception {
		Cookie cookie = refreshCookie(login(PASSWORD).andReturn());

		mvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/auth/refresh").cookie(cookie).header("Origin", "https://evil.example"))
				.andExpect(status().isForbidden());
	}

	@Test
	void preflightWorksWithoutATokenButOnlyForKnownOrigins() throws Exception {
		mvc.perform(options("/api/v1/auth/me").header("Origin", ORIGIN)
				.header("Access-Control-Request-Method", "GET")
				.header("Access-Control-Request-Headers", "authorization"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", ORIGIN))
				.andExpect(header().string("Access-Control-Allow-Credentials", "true"));
		mvc.perform(options("/api/v1/auth/me").header("Origin", "https://evil.example")
				.header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
	}

	@Test
	void invalidInputListsTheFields() throws Exception {
		login("").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fields[0].field").value("password"));
	}

	private void changeUser(Consumer<UserAccount> change) {
		TenantContext.runAs(institute.getId(), () -> {
			UserAccount user = users.findById(userId).orElseThrow();
			change.accept(user);
			users.saveAndFlush(user);
		});
	}

	private ResultActions login(String password) throws Exception {
		return login(institute.getCode(), password);
	}

	private ResultActions login(String code, String password) throws Exception {
		return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
				{"instituteCode": "%s", "username": "%s", "password": "%s"}""".formatted(code, USERNAME, password)));
	}

	private ResultActions refresh(Cookie cookie) throws Exception {
		return mvc.perform(post("/api/v1/auth/refresh").cookie(cookie).header("Origin", ORIGIN));
	}

	private ResultActions me(String token) throws Exception {
		return mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token));
	}

	private static String accessToken(MvcResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
	}

	private static Cookie refreshCookie(MvcResult result) {
		return result.getResponse().getCookie("classlink_refresh");
	}
}
