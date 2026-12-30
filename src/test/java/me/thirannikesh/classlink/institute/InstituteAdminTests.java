package me.thirannikesh.classlink.institute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.institute.JoinFeeRule;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.notification.SmsMessage;
import me.thirannikesh.classlink.entity.notification.SmsStatus;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.repository.notification.SmsMessageRepository;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Settings, staff accounts, the audit log and language choice. */
class InstituteAdminTests extends IntegrationTest {

	private static final String GRADES = "[{\"grade\": \"A\", \"minPercentage\": 80}, "
			+ "{\"grade\": \"F\", \"minPercentage\": 0}]";

	@Autowired
	private InstituteSettingRepository settings;
	@Autowired
	private GradeBoundaryRepository grades;

	@Autowired
	private SmsMessageRepository messages;

	private Institute institute;
	private String owner;

	@BeforeEach
	void createInstitute() {
		institute = instituteWithSettings();
		owner = tokenFor(institute, Role.OWNER);
	}

	@Test
	void ownerChangesSettingsAndTheChangeIsRecorded() throws Exception {
		for (JoinFeeRule rule : JoinFeeRule.values()) {
			updateSettings(owner, version(), rule.name(), 30, GRADES).andExpect(status().isOk())
					.andExpect(jsonPath("$.joinFeeRule").value(rule.name()))
					.andExpect(jsonPath("$.grades.length()").value(2));
		}
		mvc.perform(as(owner, get("/api/v1/audit-log").param("action", "SETTINGS_CHANGED")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].oldValues.joinFeeRule").value("PRO_RATA"))
				.andExpect(jsonPath("$.items[0].newValues.joinFeeRule").value("FREE_JOIN_MONTH"))
				.andExpect(jsonPath("$.items[0].actorRole").value("OWNER"))
				// Students may not ask the AI until the owner turns it on.
				.andExpect(jsonPath("$.items[2].oldValues.studentAiEnabled").value(false))
				.andExpect(jsonPath("$.items[2].newValues.studentAiEnabled").value(true));
	}

	@Test
	void twoOwnersCannotOverwriteEachOther() throws Exception {
		int version = version();
		updateSettings(owner, version, "FULL_MONTH", 30, GRADES).andExpect(status().isOk());

		updateSettings(owner, version, "PRO_RATA", 30, GRADES).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
	}

	@Test
	void settingsMustMakeSense() throws Exception {
		updateSettings(owner, version(), "FULL_MONTH", 10, GRADES).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ABSENT_BEFORE_LATE"));
		updateSettings(owner, version(), "FULL_MONTH", 30, "[{\"grade\": \"A\", \"minPercentage\": 80}]")
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_GRADES"));
	}

	@Test
	void ownerManagesStaff() throws Exception {
		String email = "teacher@example.com";
		int id = JsonPath.read(createStaff(owner, email, "TEACHER").andExpect(status().isCreated())
				.andExpect(jsonPath("$.passwordSet").value(false)).andReturn().getResponse().getContentAsString(),
				"$.id");
		createStaff(owner, email, "TEACHER").andExpect(status().isConflict());
		createStaff(owner, "x@example.com", "OWNER").andExpect(status().isBadRequest());
		assertThat(jdbc.queryForObject("select count(*) from sms_message where institute_id = ?", Integer.class,
				institute.getId())).isEqualTo(1);

		mvc.perform(as(owner, get("/api/v1/staff").param("role", "TEACHER"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(1));
		updateStaff(owner, id, "TEACHER", "INACTIVE").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INACTIVE"));
		mvc.perform(as(owner, get("/api/v1/audit-log"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].action").value("ACCOUNT_DEACTIVATED"))
				.andExpect(jsonPath("$.items[1].action").value("ACCOUNT_CREATED"));
	}

	@Test
	void anotherInstituteSeesAndChangesNothing() throws Exception {
		int id = JsonPath.read(createStaff(owner, "t@example.com", "TEACHER").andReturn().getResponse()
				.getContentAsString(), "$.id");
		String otherOwner = tokenFor(instituteWithSettings(), Role.OWNER);

		updateStaff(otherOwner, id, "OFFICE", "INACTIVE").andExpect(status().isNotFound());
		mvc.perform(as(otherOwner, get("/api/v1/staff"))).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(as(otherOwner, get("/api/v1/audit-log"))).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(as(otherOwner, get("/api/v1/settings")))
				.andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not(institute.getCode())));
		mvc.perform(as(owner, get("/api/v1/staff"))).andExpect(jsonPath("$.items[0].status").value("ACTIVE"));
	}

	@Test
	void rolesAreLimited() throws Exception {
		String office = tokenFor(institute, Role.OFFICE);
		mvc.perform(as(office, get("/api/v1/settings"))).andExpect(status().isOk());
		updateSettings(office, 0, "FULL_MONTH", 30, GRADES).andExpect(status().isForbidden());
		createStaff(office, "y@example.com", "OFFICE").andExpect(status().isForbidden());

		for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
			String token = tokenFor(institute, role);
			for (String path : List.of("/api/v1/settings", "/api/v1/staff", "/api/v1/audit-log")) {
				mvc.perform(as(token, get(path))).andExpect(status().isForbidden());
			}
		}
	}

	@Test
	void anyUserCanChooseTheirLanguage() throws Exception {
		String parent = tokenFor(institute, Role.PARENT);
		mvc.perform(json(as(parent, put("/api/v1/me/language")), "{\"language\": \"SI\"}"))
				.andExpect(status().isNoContent());
		mvc.perform(as(parent, get("/api/v1/auth/me"))).andExpect(jsonPath("$.language").value("SI"));
	}

	@Test
	void ownerSetsTheLogo() throws Exception {
		mvc.perform(as(owner, get("/api/v1/settings/logo"))).andExpect(status().isNotFound());
		uploadLogo(owner, picture("png", 40)).andExpect(status().isNoContent());
		byte[] jpeg = picture("jpg", 40);
		uploadLogo(owner, jpeg).andExpect(status().isNoContent());

		mvc.perform(as(tokenFor(institute, Role.PARENT), get("/api/v1/settings/logo"))).andExpect(status().isOk())
				.andExpect(content().contentType("image/jpeg")).andExpect(content().bytes(jpeg));
		mvc.perform(as(owner, get("/api/v1/settings"))).andExpect(jsonPath("$.hasLogo").value(true));
		mvc.perform(as(tokenFor(instituteWithSettings(), Role.OWNER), get("/api/v1/settings/logo")))
				.andExpect(status().isNotFound());
		mvc.perform(as(owner, get("/api/v1/audit-log")))
				.andExpect(jsonPath("$.items[0].newValues.logo").value("UPDATED"));

		mvc.perform(as(owner, delete("/api/v1/settings/logo"))).andExpect(status().isNoContent());
		mvc.perform(as(owner, get("/api/v1/settings/logo"))).andExpect(status().isNotFound());
	}

	@Test
	void anyoneSeesTheNameAndLogoOfAnActiveInstituteOnly() throws Exception {
		String page = "/api/v1/public/institutes/" + institute.getCode();
		mvc.perform(get(page)).andExpect(status().isOk()).andExpect(jsonPath("$.name").value(institute.getName()))
				.andExpect(jsonPath("$.hasLogo").value(false)).andExpect(jsonPath("$.length()").value(2));
		mvc.perform(get(page + "/logo")).andExpect(status().isNotFound());
		uploadLogo(owner, picture("png", 40)).andExpect(status().isNoContent());
		mvc.perform(get(page.toUpperCase().replace("/API/V1/PUBLIC/INSTITUTES/", "/api/v1/public/institutes/")))
				.andExpect(jsonPath("$.hasLogo").value(true));
		mvc.perform(get(page + "/logo")).andExpect(status().isOk());
		mvc.perform(get("/api/v1/public/institutes/" + instituteWithSettings().getCode() + "/logo"))
				.andExpect(status().isNotFound());

		jdbc.update("update institute set status = 'SUSPENDED' where id = ?", institute.getId());
		mvc.perform(get(page)).andExpect(status().isNotFound());
		mvc.perform(get(page + "/logo")).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/public/institutes/nosuchcode")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("INSTITUTE_NOT_FOUND"));
	}

	@Test
	void logoMustBeASmallPicture() throws Exception {
		uploadLogo(owner, "<svg onload='alert(1)'/>".getBytes()).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_LOGO"));
		uploadLogo(owner, picture("gif", 40)).andExpect(jsonPath("$.code").value("INVALID_LOGO"));
		uploadLogo(owner, Arrays.copyOf(picture("png", 40), 50))
				.andExpect(jsonPath("$.code").value("INVALID_LOGO"));
		uploadLogo(owner, picture("png", 2001)).andExpect(jsonPath("$.code").value("LOGO_TOO_LARGE"));
		uploadLogo(owner, new byte[1024 * 1024 + 1]).andExpect(jsonPath("$.code").value("LOGO_TOO_LARGE"));
		uploadLogo(tokenFor(institute, Role.OFFICE), picture("png", 40)).andExpect(status().isForbidden());
	}

	@Test
	void ownerIsWarnedNearTheSmsLimit() throws Exception {
		expectUsage(0, "OK");
		insertSentSms(799);
		expectUsage(799, "OK");
		insertSentSms(1);
		expectUsage(800, "NEAR_LIMIT");
		insertSentSms(200);
		expectUsage(1000, "LIMIT_REACHED");
		mvc.perform(as(tokenFor(institute, Role.TEACHER), get("/api/v1/sms/usage"))).andExpect(status().isForbidden());
	}

	private void expectUsage(int used, String level) throws Exception {
		mvc.perform(as(owner, get("/api/v1/sms/usage"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.used").value(used)).andExpect(jsonPath("$.level").value(level));
	}

	private void insertSentSms(int parts) {
		TenantContext.runAs(institute.getId(), () -> {
			SmsMessage message = new SmsMessage();
			message.setEventType(SmsEventType.ACCOUNT_CODE);
			message.setEventKey("test:" + parts);
			message.setRecipient(randomMobile());
			message.setLanguage(Language.EN);
			message.setParts(parts);
			message.setStatus(SmsStatus.SENT);
			message.setNextAttemptAt(Instant.now());
			messages.save(message);
		});
	}

	private ResultActions uploadLogo(String token, byte[] file) throws Exception {
		return mvc.perform(multipart(HttpMethod.PUT, "/api/v1/settings/logo")
				.file(new MockMultipartFile("file", "logo.png", "image/png", file))
				.header("Authorization", "Bearer " + token));
	}

	private static byte[] picture(String format, int width) throws Exception {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, 40, BufferedImage.TYPE_INT_RGB), format, output);
		return output.toByteArray();
	}

	private Institute instituteWithSettings() {
		Institute created = newInstitute();
		TenantContext.runAs(created.getId(), () -> {
			settings.save(new InstituteSetting());
			grades.save(new GradeBoundary("W", 0));
		});
		return created;
	}

	private int version() throws Exception {
		return JsonPath.read(mvc.perform(as(owner, get("/api/v1/settings"))).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString(), "$.version");
	}

	private ResultActions updateSettings(String token, int version, String rule, int absentAfter, String gradeList)
			throws Exception {
		return mvc.perform(json(as(token, put("/api/v1/settings")), """
				{"version": %d, "name": "New name", "address": "Kandy", "contactPhone": "0812345678",
				 "receiptFooter": "Thank you", "joinFeeRule": "%s", "dueDay": 10, "lateAfterMin": 15,
				 "absentAfterMin": %d, "showRank": true, "attendanceAlertRate": 75, "studentAiEnabled": true, "studentAiDailyLimit": 5,
				 "paymentSmsEnabled": false, "arrivalSmsEnabled": true, "departureSmsEnabled": false,
				 "absenceSmsEnabled": true, "latePaymentSmsEnabled": false, "feeLockEnabled": true, "feeLockDays": 14,
				 "absenceLockEnabled": true, "absenceLockCount": 4, "grades": %s}""".formatted(version, rule, absentAfter, gradeList)));
	}

	private ResultActions createStaff(String token, String email, String role) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/staff")), """
				{"fullName": "Nimal Silva", "email": "%s", "mobile": "077 123 4567", "role": "%s",
				 "language": "EN"}""".formatted(email, role)));
	}

	private ResultActions updateStaff(String token, int id, String role, String status) throws Exception {
		return mvc.perform(json(as(token, patch("/api/v1/staff/" + id)), """
				{"fullName": "Nimal Silva", "mobile": "0771234567", "role": "%s", "status": "%s"}"""
				.formatted(role, status)));
	}
}
