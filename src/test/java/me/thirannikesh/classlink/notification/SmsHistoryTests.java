package me.thirannikesh.classlink.notification;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** What the owner and the office see of the sent messages (SMS-8). */
class SmsHistoryTests extends IntegrationTest {

	@Autowired
	private SmsService sms;
	@Autowired
	private TransactionTemplate transaction;

	private Institute institute;

	@BeforeEach
	void queueMessages() {
		institute = newInstitute();
		TenantContext.runAs(institute.getId(), () -> transaction.executeWithoutResult(status -> {
			sms.queue(SmsEventType.STUDENT_LEFT, "left:1", "+94771234567", null, Language.EN,
					Map.of("institute", "Test", "student", "Amara", "class", "Maths", "time", "5.30 pm"));
			sms.queue(SmsEventType.ACCOUNT_CODE, "code:1", "+94771234568", null, Language.EN,
					Map.of("institute", "Test", "code", "918273"));
		}));
	}

	@Test
	void ownerAndOfficeSeeMessagesButNeverALoginCode() throws Exception {
		jdbc.update("update sms_message set failure_reason = 'Bad text: 918273' where institute_id = ? and event_key = 'code:1'",
				institute.getId());
		for (Role role : List.of(Role.OWNER, Role.OFFICE)) {
			mvc.perform(as(tokenFor(institute, role), get("/api/v1/sms"))).andExpect(status().isOk())
					.andExpect(jsonPath("$.items.length()", is(2)))
					.andExpect(jsonPath("$.items[0].type", is("ACCOUNT_CODE")))
					.andExpect(jsonPath("$.items[0].text", nullValue()))
					.andExpect(jsonPath("$.items[1].text", is("Test: Amara left Maths at 5.30 pm.")))
					.andExpect(content().string(not(containsString("918273"))));
		}
	}

	@Test
	void findsByNumberAndStatus() throws Exception {
		String owner = tokenFor(institute, Role.OWNER);
		mvc.perform(as(owner, get("/api/v1/sms?mobile=077 123 4567"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()", is(1)))
				.andExpect(jsonPath("$.items[0].recipient", is("+94771234567")));
		mvc.perform(as(owner, get("/api/v1/sms?status=QUEUED"))).andExpect(jsonPath("$.items.length()", is(2)));
		mvc.perform(as(owner, get("/api/v1/sms?status=SENT"))).andExpect(jsonPath("$.items.length()", is(0)));
	}

	@Test
	void othersAreRefusedAndInstitutesAreSeparate() throws Exception {
		for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
			mvc.perform(as(tokenFor(institute, role), get("/api/v1/sms"))).andExpect(status().isForbidden());
		}
		mvc.perform(as(platformAdminToken(), get("/api/v1/sms"))).andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/sms")).andExpect(status().isUnauthorized());
		mvc.perform(as(tokenFor(newInstitute(), Role.OWNER), get("/api/v1/sms"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()", is(0)));
	}
}
