package me.thirannikesh.classlink;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import me.thirannikesh.classlink.entity.account.PlatformAdmin;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.integration.ai.AiProvider;
import me.thirannikesh.classlink.integration.sms.SmsProvider;
import me.thirannikesh.classlink.repository.account.PlatformAdminRepository;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.security.AccessTokenService;
import me.thirannikesh.classlink.tenant.TenantContext;

/**
 * Base of all tests that need the application. They share one setup, so it starts only once.
 * Data stays in the test database, so each test creates its own institute.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTest {

	protected static final String PASSWORD = "Correct-horse-1";

	private static String passwordHash;

	@MockitoBean
	protected SmsProvider smsProvider;
	@MockitoBean
	protected AiProvider aiProvider;
	@Autowired
	protected MockMvc mvc;
	@Autowired
	protected JdbcTemplate jdbc;
	@Autowired
	protected InstituteRepository institutes;
	@Autowired
	protected UserAccountRepository users;
	@Autowired
	protected PlatformAdminRepository admins;
	@Autowired
	private AccessTokenService accessTokens;
	@Autowired
	private PasswordEncoder passwords;

	protected static String randomCode() {
		return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 11);
	}

	protected static String randomMobile() {
		return "+9477" + ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
	}

	protected Institute newInstitute() {
		Institute institute = new Institute();
		institute.setCode(randomCode());
		institute.setName("Test Institute");
		institute.setAddress("Colombo");
		institute.setContactPhone("+94112345678");
		institute.setStatus(InstituteStatus.ACTIVE);
		institute.setSmsLimit(1000);
		return institutes.saveAndFlush(institute);
	}

	protected UserAccount newUser(Institute institute, Role role, String username) {
		return TenantContext.callAs(institute.getId(), () -> {
			UserAccount user = new UserAccount();
			user.setUsername(username);
			user.setFullName("Test " + role);
			user.setRole(role);
			user.setMobile(randomMobile());
			user.setPasswordHash(hash());
			return users.saveAndFlush(user);
		});
	}

	protected String tokenFor(Institute institute, Role role) {
		return accessTokens.create(newUser(institute, role, UUID.randomUUID() + "@example.com"));
	}

	/** Logs in as someone the application created, such as a parent. */
	protected String tokenOf(Institute institute, long userId) {
		return accessTokens.create(TenantContext.callAs(institute.getId(), () -> users.findById(userId).orElseThrow()));
	}

	protected String platformAdminToken() {
		PlatformAdmin admin = new PlatformAdmin();
		admin.setEmail(UUID.randomUUID() + "@example.com");
		admin.setFullName("Platform Admin");
		admin.setPasswordHash(hash());
		return accessTokens.create(admins.saveAndFlush(admin));
	}

	protected static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
		return request.header("Authorization", "Bearer " + token);
	}

	protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private String hash() {
		if (passwordHash == null) {
			passwordHash = passwords.encode(PASSWORD);
		}
		return passwordHash;
	}
}
