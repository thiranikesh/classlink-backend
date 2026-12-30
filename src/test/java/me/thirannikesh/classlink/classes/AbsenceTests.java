package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.service.attendance.AbsenceService;
import me.thirannikesh.classlink.service.fee.FeeReminderService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Absences (ATT-7 to ATT-10), messages about late fees, and locks at the door (ATT-16 to ATT-18). */
class AbsenceTests extends DoorTestBase {

	@Autowired
	private AbsenceService absences;
	@Autowired
	private FeeReminderService reminders;
	@Autowired
	private InstituteSettingRepository settings;

	private long maths;
	private long session;
	private long nimal;
	private long amara;

	@BeforeEach
	void createMaths() throws Exception {
		// The jobs go through every active institute, and earlier tests left thousands of them.
		jdbc.update("update institute set status = 'SUSPENDED' where status = 'ACTIVE' and id <> ?", institute.getId());
		createClass();
	}

	private void createClass() throws Exception {
		TenantContext.runAs(institute.getId(), () -> settings.save(new InstituteSetting()));
		maths = newClass("Maths 10", teacher, 30);
		session = sessionOf(maths, "08:00", "10:00", hall);
		nimal = child("Nimal", randomMobile(), "\"04A32B19\"");
		amara = child("Amara", randomMobile(), "\"77889900\"");
		enrol(maths, nimal, false).andExpect(status().isCreated());
		enrol(maths, amara, false).andExpect(status().isCreated());
		beganEarlier();
	}

	@Test
	void studentsWhoDidNotComeAreAbsentAndParentsAreToldOnce() throws Exception {
		at(session, -29, 60);
		result(tap("04A32B19"), "ARRIVED");
		absences.markAbsences();
		assertThat(statusOf(amara)).isNull();

		at(session, -31, 60);
		absences.markAbsences();
		absences.markAbsences();
		assertThat(statusOf(amara)).isEqualTo("ABSENT");
		assertThat(statusOf(nimal)).isEqualTo("LATE");
		assertThat(messages("STUDENT_ABSENT")).singleElement().asString().matches(
				"Test Institute: Amara was absent from Maths 10 on .+, \\d{1,2}\\.\\d\\d [AP]M\\. Call 0112345678 with any questions\\.");

		// She comes after all, and the owner has turned off the usual arrival message.
		change("arrival_sms_enabled = false");
		result(tap("77889900"), "ARRIVED").andExpect(jsonPath("$.status").value("LATE")).andExpect(jsonPath("$.parentsTold").value(true));
		assertThat(messages("STUDENT_ARRIVED_AFTER_ALL")).singleElement().asString().startsWith("Test Institute: Amara has now come to Maths 10, at ");
		assertThat(count("attendance where session_id = ?", session)).isEqualTo(2);
	}

	@Test
	void nobodyIsAbsentWhenNobodyWasMarked() throws Exception {
		at(session, -31, 60);
		absences.markAbsences();
		assertThat(count("attendance where session_id = ?", session)).isZero();
		unmarked().andExpect(jsonPath("$[*].className", contains("Maths 10")));
		// The first student marked late does not make everyone else absent.
		result(tap("04A32B19"), "ARRIVED");
		absences.markAbsences();
		assertThat(messages("STUDENT_ABSENT")).isEmpty();
		unmarked().andExpect(jsonPath("$", empty()));
	}

	@Test
	void theOwnerCanTurnTheAbsenceMessageOff() throws Exception {
		at(session, -31, 60);
		result(tap("04A32B19"), "ARRIVED");
		change("absence_sms_enabled = false");
		absences.markAbsences();
		assertThat(statusOf(amara)).isEqualTo("ABSENT");
		assertThat(messages("STUDENT_ABSENT")).isEmpty();
	}

	@Test
	void oldAndCancelledClassesSendNothing() throws Exception {
		at(session, -31, 60);
		result(tap("04A32B19"), "ARRIVED");
		jdbc.update("update class_session set status = 'CANCELLED' where id = ?", session);
		absences.markAbsences();
		assertThat(statusOf(amara)).isNull();
		// The server was off, and the class ended more than three hours ago.
		jdbc.update("update class_session set status = 'SCHEDULED' where id = ?", session);
		at(session, -300, -181);
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-300), session);
		absences.markAbsences();
		assertThat(statusOf(amara)).isEqualTo("ABSENT");
		assertThat(messages("STUDENT_ABSENT")).isEmpty();
	}

	@Test
	void anExcusedStudentIsNotAbsent() throws Exception {
		String own = tokenOf(institute, teacher);
		at(session, 100, 200);
		excuse(own, amara, "Ill").andExpect(status().isNoContent());
		excuse(own, amara, " ").andExpect(status().isBadRequest());
		at(session, -31, 60);
		result(tap("04A32B19"), "ARRIVED");
		excuse(own, nimal, "Ill").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_ARRIVED"));
		absences.markAbsences();
		assertThat(statusOf(amara)).isEqualTo("EXCUSED");
		assertThat(messages("STUDENT_ABSENT")).isEmpty();
		mvc.perform(as(own, get("/api/v1/sessions/" + session + "/attendance")))
				.andExpect(jsonPath("$.students[0].status").value("EXCUSED")).andExpect(jsonPath("$.students[0].reason").value("Ill"));

		// Taken back after the others were checked, so the student is absent now.
		removeExcuse(own, session, amara, "").andExpect(status().isBadRequest());
		removeExcuse(own, amara).andExpect(status().isNoContent());
		assertThat(statusOf(amara)).isEqualTo("ABSENT");
		assertThat(messages("STUDENT_ABSENT")).hasSize(1);
		removeExcuse(own, amara).andExpect(status().isNotFound());
		assertThat(count("audit_log where institute_id = ? and action = 'ATTENDANCE_CHANGED'", institute.getId())).isEqualTo(2);
		// Before the check, the record simply goes away.
		at(session, 100, 200);
		jdbc.update("update class_session set absence_check = null where id = ?", session);
		excuse(own, amara, "Ill").andExpect(status().isNoContent());
		removeExcuse(own, amara).andExpect(status().isNoContent());
		assertThat(statusOf(amara)).isNull();

		excuse(own, amara, "Ill").andExpect(status().isNoContent());
		jdbc.update("update class_session set status = 'CANCELLED', absence_check = 'DONE' where id = ?", session);
		removeExcuse(own, amara).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_CANCELLED"));
		assertThat(messages("STUDENT_ABSENT")).hasSize(1);
	}

	@Test
	void someoneWhoJoinsDuringAClassIsNotAbsentFromIt() throws Exception {
		at(session, -31, 60);
		long sunil = child("Sunil", randomMobile(), "null");
		enrol(maths, sunil, false).andExpect(status().isCreated());
		jdbc.update("update enrolment set start_date = ? where student_id = ?", TODAY.minusDays(2), sunil);
		result(tap("04A32B19"), "ARRIVED");
		absences.markAbsences();
		assertThat(statusOf(sunil)).isNull();
		assertThat(statusOf(amara)).isEqualTo("ABSENT");
	}

	@Test
	void anExcuseDoesNotKeepAClassDateThatIsRemoved() throws Exception {
		excuse(office, amara, "Ill").andExpect(status().isNoContent());
		long slot = jdbc.queryForObject("select slot_id from class_session where id = ?", Long.class, session);
		mvc.perform(json(as(office, put("/api/v1/classes/" + maths + "/slots/" + slot)), slot(DAY, "11:00", "13:00", hall, TODAY)))
				.andExpect(status().is2xxSuccessful());
		assertThat(count("class_session where id = ?", session)).isZero();
		assertThat(count("attendance where institute_id = ?", institute.getId())).isZero();
	}

	@Test
	void onlyTheTeacherAndTheOfficeExcuse() throws Exception {
		String other = tokenOf(institute, newTeacher());
		excuse(other, amara, "x").andExpect(status().isNotFound());
		removeExcuse(other, amara).andExpect(status().isNotFound());
		long stranger = child("Sunil", randomMobile(), "null");
		excuse(office, stranger, "x").andExpect(status().isNotFound());
		for (Role role : List.of(Role.STUDENT, Role.PARENT)) {
			excuse(tokenFor(institute, role), amara, "x").andExpect(status().isForbidden());
			removeExcuse(tokenFor(institute, role), amara).andExpect(status().isForbidden());
		}
		for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
			String token = tokenFor(institute, role);
			mvc.perform(as(token, get("/api/v1/door/unmarked-classes"))).andExpect(status().isForbidden());
			letIn(token, amara, "x").andExpect(status().isForbidden());
		}
	}

	@Test
	void parentsAreToldAboutLateFeesAtMostThreeTimes() throws Exception {
		long science = newClass("Science 10", newTeacher(), 30);
		enrol(science, nimal, true).andExpect(status().isCreated());
		due(0);
		reminders.remindParents();
		assertThat(messages("PAYMENT_LATE")).isEmpty();

		due(-1);
		reminders.remindParents();
		reminders.remindParents();
		assertThat(messages("PAYMENT_LATE")).containsExactlyInAnyOrder(
				"Test Institute: fees of Nimal are late: Rs. 4,000.00 for Maths 10, Science 10. Call 0112345678 with any questions.",
				"Test Institute: fees of Amara are late: Rs. 2,000.00 for Maths 10. Call 0112345678 with any questions.");

		pay(amara);
		for (int again = 2; again <= 5; again++) {
			reminded(6);
			reminders.remindParents();
			assertThat(messages("PAYMENT_LATE")).hasSize(Math.min(again, 4));
			reminded(7);
			reminders.remindParents();
			assertThat(messages("PAYMENT_LATE")).hasSize(Math.min(again + 1, 4));
		}
	}

	@Test
	void theOwnerCanTurnTheLateFeeMessageOff() throws Exception {
		due(-1);
		change("late_payment_sms_enabled = false");
		reminders.remindParents();
		assertThat(messages("PAYMENT_LATE")).isEmpty();
		change("late_payment_sms_enabled = true");
		reminders.remindParents();
		assertThat(messages("PAYMENT_LATE")).hasSize(2);
	}

	@Test
	void aLateFeeLocksTheDoorUntilItIsPaid() throws Exception {
		at(session, 10, 120);
		due(-8);
		change("fee_lock_enabled = true, fee_lock_days = 8");
		result(tap("77889900"), "ARRIVED").andExpect(jsonPath("$.lock").isEmpty());

		change("fee_lock_days = 7");
		result(tap("04A32B19"), "NOT_LET_IN").andExpect(jsonPath("$.lock.overdue").value(2000))
				.andExpect(jsonPath("$.lock.absences").isEmpty()).andExpect(jsonPath("$.parentsTold").value(true))
				.andExpect(jsonPath("$.studentId").value(nimal));
		result(tap("04A32B19"), "NOT_LET_IN");
		assertThat(messages("STUDENT_ARRIVED")).hasSize(1);
		assertThat(messages("STUDENT_NOT_LET_IN")).singleElement().asString().matches("Test Institute: Nimal came to Maths 10 at "
				+ "\\d{1,2}\\.\\d\\d [AP]M but was not let in\\. Late fees: Rs\\. 2,000\\.00\\. Please call 0112345678\\.");
		// It is not an absence, because the student came.
		at(session, -31, 60);
		absences.markAbsences();
		assertThat(statusOf(nimal)).isEqualTo("NOT_LET_IN");
		assertThat(messages("STUDENT_ABSENT")).isEmpty();
		excuse(office, nimal, "x").andExpect(status().isConflict());

		// Parents hear that the student is inside now, even without the usual message.
		change("arrival_sms_enabled = false");
		pay(nimal);
		result(tap("04A32B19"), "ARRIVED").andExpect(jsonPath("$.parentsTold").value(true));
		assertThat(messages("STUDENT_ARRIVED_AFTER_ALL")).hasSize(1);
	}

	@Test
	void aRefusedStudentCanComeWhenTheClassMoves() throws Exception {
		change("fee_lock_enabled = true");
		due(-30);
		at(session, 30, 120);
		result(tap("04A32B19"), "NOT_LET_IN");
		move(TODAY.plusDays(1), 0, "13:00", "15:00").andExpect(status().isOk());
		assertThat(statusOf(nimal)).isNull();
		at(session, 40, 130);
		result(tap("04A32B19"), "NOT_LET_IN");
		assertThat(messages("STUDENT_NOT_LET_IN")).hasSize(2);
	}

	@Test
	void theOfficeLetsAStudentInForOneDay() throws Exception {
		at(session, 10, 120);
		due(-30);
		letIn(office, nimal, "x").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STUDENT_NOT_LOCKED"));
		change("fee_lock_enabled = true");
		result(tap("04A32B19"), "NOT_LET_IN");
		letIn(office, nimal, "").andExpect(status().isBadRequest());
		letIn(office, nimal, "Pays tomorrow").andExpect(status().isNoContent());
		assertThat(count("audit_log where institute_id = ? and action = 'STUDENT_LET_IN' and reason = 'Pays tomorrow'", institute.getId())).isEqualTo(1);
		result(tap("04A32B19"), "ARRIVED");
		// The next day the fee still locks the door.
		jdbc.update("delete from attendance where session_id = ?", session);
		jdbc.update("update door_pass set given_at = ? where student_id = ?", time(-24 * 60), nimal);
		result(tap("04A32B19"), "NOT_LET_IN");
	}

	@Test
	void absencesInARowLockTheDoor() throws Exception {
		change("absence_lock_enabled = true, absence_lock_count = 2");
		List<Long> dates = jdbc.queryForList("select id from class_session where class_id = ? order by starts_at", Long.class, maths);
		long first = dates.get(1);
		long second = dates.get(2);
		missed(first, -3000);
		at(session, 10, 120);
		// Also when the last of them was excused.
		missed(second, -1600);
		jdbc.update("update attendance set status = 'EXCUSED' where session_id = ?", second);
		result(tap("04A32B19"), "ARRIVED");
		jdbc.update("delete from attendance where session_id = ?", session);

		jdbc.update("update attendance set status = 'ABSENT' where session_id = ?", second);
		result(tap("04A32B19"), "NOT_LET_IN").andExpect(jsonPath("$.lock.absences").value(2)).andExpect(jsonPath("$.lock.overdue").isEmpty());
		assertThat(messages("STUDENT_NOT_LET_IN")).singleElement().asString().contains("Classes missed in a row: 2.");
		// Without a class now, the office still sees the lock and can open it.
		at(session, 300, 400);
		result(tap("04A32B19"), "NO_CLASS").andExpect(jsonPath("$.lock.absences").value(2));
		letIn(office, nimal, "Was in hospital").andExpect(status().isNoContent());
		result(tap("04A32B19"), "NO_CLASS").andExpect(jsonPath("$.lock").isEmpty());
		// The day after, the old absences no longer count.
		jdbc.update("update door_pass set given_at = ? where student_id = ?", time(-1500), nimal);
		at(session, 10, 120);
		result(tap("04A32B19"), "ARRIVED");
	}

	@Test
	void institutesDoNotReachEachOther() throws Exception {
		at(session, -31, 60);
		long firstSession = session;
		long firstAmara = amara;
		result(tap("04A32B19"), "ARRIVED");
		due(-30);
		change("fee_lock_enabled = true");
		String first = office;

		use(newInstitute());
		createClass();
		excuse(office, firstSession, firstAmara, "x").andExpect(status().isNotFound());
		removeExcuse(office, firstSession, firstAmara, "x").andExpect(status().isNotFound());
		letIn(office, firstAmara, "x").andExpect(status().isNotFound());
		at(session, -31, 60);
		absences.markAbsences();
		reminders.remindParents();
		// Nobody was marked here, although someone was in the other institute.
		unmarked().andExpect(jsonPath("$[*].sessionId", contains((int) session)));
		assertThat(messages("STUDENT_ABSENT")).isEmpty();
		assertThat(messages("PAYMENT_LATE")).isEmpty();
		mvc.perform(as(first, get("/api/v1/door/unmarked-classes"))).andExpect(jsonPath("$", empty()));
		assertThat(jdbc.queryForObject("select status from attendance where session_id = ? and student_id = ?", String.class, firstSession,
				firstAmara)).isEqualTo("ABSENT");
	}

	private ResultActions move(LocalDate day, int version, String start, String end) throws Exception {
		return send("/sessions/" + session + "/move", """
				{"version": %d, "date": "%s", "startTime": "%s", "endTime": "%s", "hallId": %d, "reason": "Rain"}"""
				.formatted(version, day, start, end, hall));
	}

	private void missed(long date, int start) {
		at(date, start, start + 60);
		jdbc.update("insert into attendance (institute_id, session_id, student_id, status, created_at) values (?, ?, ?, 'ABSENT', now(6))",
				institute.getId(), date, nimal);
	}

	private void change(String values) {
		jdbc.update("update institute_setting set " + values + " where institute_id = ?", institute.getId());
	}

	private void due(int days) {
		jdbc.update("update fee_record set due_date = ? where institute_id = ?", TODAY.plusDays(days), institute.getId());
	}

	private void reminded(int daysAgo) {
		jdbc.update("update fee_record set reminded_on = ? where institute_id = ?", TODAY.minusDays(daysAgo), institute.getId());
		// Each day has its own message.
		jdbc.update("update sms_message set event_key = ? where institute_id = ? and event_key like concat('PAYMENT_LATE:%', ?)",
				"old:" + UUID.randomUUID(), institute.getId(), TODAY.toString());
	}

	private void pay(long student) throws Exception {
		long fee = read(mvc.perform(as(office, get("/api/v1/fee-records?studentId=" + student))), "$.items[0].id");
		send("/payments", """
				{"studentId": %d, "method": "CASH", "key": "%s", "items": [{"feeRecordId": %d, "amount": 2000}]}"""
				.formatted(student, UUID.randomUUID(), fee)).andExpect(status().isCreated());
	}

	private String statusOf(long student) {
		return jdbc.queryForList("select status from attendance where session_id = ? and student_id = ?", String.class, session, student)
				.stream().findFirst().orElse(null);
	}

	private ResultActions unmarked() throws Exception {
		return mvc.perform(as(office, get("/api/v1/door/unmarked-classes"))).andExpect(status().isOk());
	}

	private ResultActions letIn(String token, long student, String reason) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/students/" + student + "/door-pass")), "{\"reason\": \"%s\"}".formatted(reason)));
	}

	private ResultActions excuse(String token, long student, String reason) throws Exception {
		return excuse(token, session, student, reason);
	}

	private ResultActions excuse(String token, long date, long student, String reason) throws Exception {
		return mvc.perform(json(as(token, put("/api/v1/sessions/" + date + "/students/" + student + "/excuse")),
				"{\"reason\": \"%s\"}".formatted(reason)));
	}

	private ResultActions removeExcuse(String token, long student) throws Exception {
		return removeExcuse(token, session, student, "Entered by mistake");
	}

	private ResultActions removeExcuse(String token, long date, long student, String reason) throws Exception {
		return mvc.perform(json(as(token, delete("/api/v1/sessions/" + date + "/students/" + student + "/excuse")),
				"{\"reason\": \"%s\"}".formatted(reason)));
	}
}
