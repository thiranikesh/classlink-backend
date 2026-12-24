package me.thirannikesh.classlink.institute;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.entity.institute.JoinFeeRule;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Settings, staff accounts, the audit log and language choice. */
class InstituteAdminTests extends IntegrationTest {

	private static final String GRADES = "[{\"grade\": \"A\", \"minPercentage\": 80}, "
			+ "{\"grade\": \"F\", \"minPercentage\": 0}]";

	@Autowired
	private InstituteSettingRepository settings;
	@Autowired
	private GradeBoundaryRepository grades;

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
				.andExpect(jsonPath("$.items[0].actorRole").value("OWNER"));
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
				 "absentAfterMin": %d, "showRank": true, "attendanceAlertRate": 75, "studentAiDailyLimit": 5,
				 "paymentSmsEnabled": false, "grades": %s}""".formatted(version, rule, absentAfter, gradeList)));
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
