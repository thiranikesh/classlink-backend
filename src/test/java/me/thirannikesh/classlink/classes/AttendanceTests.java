package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;

/** Student cards, the door page and its SMS (STU-7, ATT-1 to ATT-5). */
class AttendanceTests extends ClassTestBase {

	private long maths;
	private long session;
	private String mother;
	private long nimal;

	@BeforeEach
	void createMaths() throws Exception {
		createClass();
	}

	private void createClass() throws Exception {
		maths = newClass("Maths 10", teacher, 30);
		session = sessionOf(maths, "08:00", "10:00", hall);
		mother = randomMobile();
		nimal = child("Nimal", mother, "\"04:a3:2b:19\"");
		enrol(maths, nimal, false).andExpect(status().isCreated());
		beganEarlier();
	}

	@Test
	void theFirstTapTellsParentsOfTheArrivalAndTheNextOneOfLeaving() throws Exception {
		at(session, 10, 120);
		result(tap("04A32B19"), "ARRIVED").andExpect(jsonPath("$.studentName").value("Nimal"))
				.andExpect(jsonPath("$.session.className").value("Maths 10")).andExpect(jsonPath("$.status").value("PRESENT"))
				.andExpect(jsonPath("$.parentsTold").value(true)).andExpect(jsonPath("$.fee.balance").value(2000));
		String month = Month.from(TODAY).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
		assertThat(messages("STUDENT_ARRIVED")).singleElement().asString()
				.matches("Test Institute: Nimal arrived for Maths 10 at \\d{1,2}\\.\\d\\d [AP]M\\. " + month
						+ " fee: Rs\\. 2,000\\.00 to pay\\.");
		// A second tap by mistake.
		result(tap("04a32b19"), "ALREADY_MARKED").andExpect(jsonPath("$.leftAt").isEmpty());

		// Two hours later, when the class is over.
		at(session, -110, -5);
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-120), session);
		result(tap("04A32B19"), "LEFT").andExpect(jsonPath("$.parentsTold").value(true));
		assertThat(messages("STUDENT_LEFT")).singleElement().asString()
				.matches("Test Institute: Nimal left Maths 10 at \\d{1,2}\\.\\d\\d [AP]M\\.");
		result(tap("04A32B19"), "ALREADY_MARKED").andExpect(jsonPath("$.leftAt").isNotEmpty());
		assertThat(messages("STUDENT_ARRIVED")).hasSize(1);
		assertThat(messages("STUDENT_LEFT")).hasSize(1);
	}

	@Test
	void latenessAndFeesAreShownButNeverStopAStudent() throws Exception {
		at(session, -16, 60);
		jdbc.update("update fee_record set due_date = ? where institute_id = ?", TODAY.minusDays(1), institute.getId());
		result(tap(numberOf(nimal)), "ARRIVED").andExpect(jsonPath("$.status").value("LATE"))
				.andExpect(jsonPath("$.overdue").value(2000)).andExpect(jsonPath("$.fee.status").value("OVERDUE"));
		assertThat(count("attendance where session_id = ? and method = 'STUDENT_ID'", session)).isEqualTo(1);

		long sunil = child("Sunil", randomMobile(), "null");
		enrol(maths, sunil, false).andExpect(status().isCreated());
		beganEarlier();
		long fee = read(mvc.perform(as(office, get("/api/v1/fee-records?studentId=" + sunil))), "$.items[0].id");
		send("/payments", """
				{"studentId": %d, "method": "CASH", "key": "%s", "items": [{"feeRecordId": %d, "amount": 2000}]}"""
				.formatted(sunil, java.util.UUID.randomUUID(), fee)).andExpect(status().isCreated());
		result(tap(numberOf(sunil).toLowerCase(Locale.ROOT)), "ARRIVED").andExpect(jsonPath("$.overdue").value(0));
		assertThat(messages("STUDENT_ARRIVED")).anyMatch(text -> text.endsWith(" fee: paid."));
	}

	@Test
	void theDoorFindsTheClassByItself() throws Exception {
		at(session, 62, 180);
		result(tap("04A32B19"), "NO_CLASS");
		at(session, -120, -1);
		result(tap("04A32B19"), "NO_CLASS");
		at(session, 10, 120);
		jdbc.update("update class_session set status = 'CANCELLED' where id = ?", session);
		result(tap("04A32B19"), "NO_CLASS");
		jdbc.update("update class_session set status = 'SCHEDULED' where id = ?", session);

		long science = newClass("Science 10", newTeacher(), 30);
		long other = sessionOf(science, "12:00", "13:00", hall);
		at(other, 20, 100);
		// Nimal is not in that class.
		result(tap("04A32B19", other), "NO_CLASS");
		enrol(science, nimal, true).andExpect(status().isCreated());
		beganEarlier();
		result(tap("04A32B19"), "CHOOSE").andExpect(jsonPath("$.choices[*].className", containsInAnyOrder("Maths 10", "Science 10")));
		assertThat(count("attendance where institute_id = ?", institute.getId())).isZero();
		result(tap("04A32B19", other), "ARRIVED").andExpect(jsonPath("$.session.className").value("Science 10"));
		result(tap("04A32B19", other), "ALREADY_MARKED");
	}

	@Test
	void aForgottenTapDoesNotLookLikeLeavingLater() throws Exception {
		long science = scienceWithNimal();
		at(session, 0, 60);
		at(science, 200, 300);
		result(tap("04A32B19"), "ARRIVED");
		// Hours later, for the next class.
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-140), session);
		at(session, -130, -20);
		at(science, 10, 100);
		result(tap("04A32B19"), "ARRIVED").andExpect(jsonPath("$.session.className").value("Science 10"));
		assertThat(messages("STUDENT_LEFT")).isEmpty();
		// Leaving Science does not go back to Maths.
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-60), science);
		at(science, -50, -1);
		result(tap("04A32B19"), "LEFT").andExpect(jsonPath("$.session.className").value("Science 10"));
		jdbc.update("update attendance set left_at = ? where session_id = ?", time(-5), science);
		result(tap("04A32B19"), "NO_CLASS");
		assertThat(messages("STUDENT_LEFT")).hasSize(1);
	}

	@Test
	void aStudentCanStayForTheNextClass() throws Exception {
		long science = scienceWithNimal();
		at(session, 0, 60);
		at(science, 200, 300);
		result(tap("04A32B19"), "ARRIVED");
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-70), session);
		at(session, -61, -1);
		at(science, -1, 60);
		result(tap("04A32B19"), "LEFT").andExpect(jsonPath("$.session.className").value("Maths 10"))
				.andExpect(jsonPath("$.choices[*].className", contains("Science 10")));
		result(tap("04A32B19"), "ALREADY_MARKED");
		result(tap("04A32B19", science), "ARRIVED").andExpect(jsonPath("$.status").value("PRESENT"));
	}

	@Test
	void aStudentCanLeaveAClassThatWasCancelled() throws Exception {
		at(session, 40, 120);
		result(tap("04A32B19"), "ARRIVED");
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-15), session);
		result(tap("04A32B19"), "ALREADY_MARKED");
		jdbc.update("update class_session set status = 'CANCELLED' where id = ?", session);
		result(tap("04A32B19"), "LEFT");
		assertThat(messages("STUDENT_LEFT")).hasSize(1);
	}

	@Test
	void aChangedWeeklyTimeKeepsTheDateToWhichStudentsCame() throws Exception {
		at(session, 30, 120);
		result(tap("04A32B19"), "ARRIVED");
		long slot = jdbc.queryForObject("select slot_id from class_session where id = ?", Long.class, session);
		var day = jdbc.queryForObject("select planned_date from class_session where id = ?", java.sql.Date.class, session).toLocalDate();
		mvc.perform(json(as(office, put("/api/v1/classes/" + maths + "/slots/" + slot)),
				slot(day.getDayOfWeek().getValue(), "11:00", "13:00", hall, day))).andExpect(status().is2xxSuccessful());
		assertThat(count("class_session where class_id = ? and planned_date = ?", maths, day)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select min(valid_from) from timetable_slot where class_id = ? and start_time = '11:00'",
				java.sql.Date.class, maths).toLocalDate()).isAfter(day);
	}

	@Test
	void eachParentGetsTheMessageInTheirLanguage() throws Exception {
		String father = randomMobile();
		long amara = id(send("/students", """
				{"fullName": "Amara", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10, "address": "Colombo",
				 "mobile": null, "consentGiven": true, "allowDuplicate": true, "cardNumber": "AB12",
				 "parents": [{"id": null, "fullName": "Mother", "mobile": "%s", "relationship": "MOTHER", "primary": true, "language": "EN"},
				  {"id": null, "fullName": "Father", "mobile": "%s", "relationship": "FATHER", "primary": false, "language": "SI"}]}"""
				.formatted(randomMobile(), father)));
		enrol(maths, amara, false).andExpect(status().isCreated());
		beganEarlier();
		at(session, 10, 120);
		result(tap("AB12"), "ARRIVED");
		assertThat(messages("STUDENT_ARRIVED")).hasSize(2);
		assertThat(jdbc.queryForObject("select text from sms_message where recipient = ? and event_type = 'STUDENT_ARRIVED'",
				String.class, father)).contains("පැමිණියා", "ගාස්තුව: Rs. 2,000.00 ගෙවීමට ඇත.").doesNotContain("{");
	}

	private long scienceWithNimal() throws Exception {
		long science = newClass("Science 10", newTeacher(), 30);
		long date = sessionOf(science, "12:00", "13:00", hall);
		enrol(science, nimal, true).andExpect(status().isCreated());
		beganEarlier();
		return date;
	}

	@Test
	void twoTapsAtTheSameMomentCountOnce() throws Exception {
		at(session, 10, 120);
		List<String> results = Collections.nCopies(4, "04A32B19").parallelStream().map(card -> {
			try {
				return JsonPath.<String>read(tap(card).andReturn().getResponse().getContentAsString(), "$.result");
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(results).containsExactlyInAnyOrder("ARRIVED", "ALREADY_MARKED", "ALREADY_MARKED", "ALREADY_MARKED");
		assertThat(messages("STUDENT_ARRIVED")).hasSize(1);
	}

	@Test
	void aLostCardStopsWorkingAtOnce() throws Exception {
		at(session, 10, 120);
		card(nimal, "77 88 99 AA").andExpect(status().isOk()).andExpect(jsonPath("$.cardNumber").value("778899AA"));
		result(tap("04A32B19"), "NOT_VALID").andExpect(jsonPath("$.studentName").isEmpty());
		assertThat(count("audit_log where institute_id = ? and action = 'CARD_REPLACED'", institute.getId())).isEqualTo(1);
		assertThat(jdbc.queryForObject("select concat(old_values->>'$.card', new_values->>'$.card') from audit_log where institute_id = ? "
				+ "and action = 'CARD_REPLACED'", String.class, institute.getId())).isEqualTo("…2B19…99AA");
		card(nimal, "778899aa").andExpect(status().isOk());
		assertThat(count("audit_log where institute_id = ? and action = 'CARD_REPLACED'", institute.getId())).isEqualTo(1);

		long sunil = child("Sunil", randomMobile(), "null");
		card(sunil, "778899AA").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CARD_IN_USE"));
		for (String wrong : List.of("", "12", "ABC-00001", "1".repeat(33))) {
			card(sunil, wrong).andExpect(status().isBadRequest());
		}
		mvc.perform(as(office, get("/api/v1/students"))).andExpect(jsonPath("$.items[*].cardNumber", contains("778899AA", null)));

		mvc.perform(as(office, delete("/api/v1/students/" + nimal + "/card"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.cardNumber").isEmpty());
		result(tap("778899AA"), "NOT_VALID");
		// The card can then be given to someone else.
		card(sunil, "778899AA").andExpect(status().isOk());

		jdbc.update("update student set status = 'INACTIVE' where id = ?", nimal);
		result(tap(numberOf(nimal)), "NOT_VALID");
		result(tap("nothing"), "NOT_VALID");
	}

	@Test
	void theOwnerDecidesWhichMessagesAreSent() throws Exception {
		jdbc.update("delete from institute_setting where institute_id = ?", institute.getId());
		jdbc.update("insert into institute_setting (institute_id, join_fee_rule, due_day, late_after_min, absent_after_min, show_rank, "
				+ "attendance_alert_rate, student_ai_enabled, student_ai_daily_limit, payment_sms_enabled, arrival_sms_enabled, "
				+ "departure_sms_enabled, created_at, updated_at) values (?, 'FULL_MONTH', 10, 15, 30, false, 75, false, 5, false, false, "
				+ "false, now(6), now(6))", institute.getId());
		at(session, 0, 120);
		result(tap("04A32B19"), "ARRIVED").andExpect(jsonPath("$.parentsTold").value(false));
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-11), session);
		at(session, -11, 60);
		result(tap("04A32B19"), "LEFT").andExpect(jsonPath("$.parentsTold").value(false));
		assertThat(messages("STUDENT_ARRIVED")).isEmpty();
		assertThat(messages("STUDENT_LEFT")).isEmpty();
	}

	@Test
	void teachersSeeWhoCameToTheirOwnClass() throws Exception {
		at(session, 0, 120);
		long amara = child("Amara", randomMobile(), "null");
		enrol(maths, amara, false).andExpect(status().isCreated());
		beganEarlier();
		tap("04A32B19");
		String own = tokenOf(institute, teacher);
		attendance(own).andExpect(status().isOk()).andExpect(jsonPath("$.students[*].studentName", contains("Amara", "Nimal")))
				.andExpect(jsonPath("$.students[*].status", contains(null, "PRESENT")));
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-20), session);
		at(session, -20, 60);
		tap("04A32B19");
		attendance(own).andExpect(jsonPath("$.students[1].leftEarly").value(true));

		attendance(tokenOf(institute, newTeacher())).andExpect(status().isNotFound());
		attendance(office).andExpect(status().isOk());
		for (Role role : List.of(Role.STUDENT, Role.PARENT)) {
			attendance(tokenFor(institute, role)).andExpect(status().isForbidden());
		}
		for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
			String token = tokenFor(institute, role);
			mvc.perform(json(as(token, post("/api/v1/door/taps")), "{\"code\": \"04A32B19\"}")).andExpect(status().isForbidden());
			mvc.perform(json(as(token, put("/api/v1/students/" + nimal + "/card")), "{\"number\": \"1234\"}"))
					.andExpect(status().isForbidden());
			mvc.perform(as(token, delete("/api/v1/students/" + nimal + "/card"))).andExpect(status().isForbidden());
		}
		mvc.perform(json(as(tokenFor(institute, Role.OWNER), post("/api/v1/door/taps")), "{\"code\": \"04A32B19\"}"))
				.andExpect(status().isOk());
	}

	@Test
	void changesOfAClassKeepArrivalsSafe() throws Exception {
		at(session, 30, 120);
		result(tap("04A32B19"), "ARRIVED");
		// Moved to a later time, after the student had already gone home.
		jdbc.update("update attendance set arrived_at = ? where session_id = ?", time(-300), session);
		result(tap("04A32B19"), "ARRIVED");
		assertThat(count("attendance where session_id = ?", session)).isEqualTo(1);
		assertThat(messages("STUDENT_ARRIVED")).isNotEmpty();
		// The class closes, but the date with an arrival stays.
		mvc.perform(json(as(office, patch("/api/v1/classes/" + maths)), classBody(0, "Maths 10", teacher, "2000", 30, TODAY, "INACTIVE")))
				.andExpect(status().isOk());
		assertThat(count("class_session where class_id = ?", maths)).isEqualTo(1);
	}

	@Test
	void institutesDoNotShareCards() throws Exception {
		at(session, 10, 120);
		Institute first = institute;
		long firstNimal = nimal;
		long firstSession = session;
		String firstNumber = numberOf(nimal);

		use(newInstitute());
		result(tap("04A32B19"), "NOT_VALID");
		result(tap(firstNumber), "NOT_VALID");
		card(firstNimal, "1234").andExpect(status().isNotFound());
		mvc.perform(as(office, delete("/api/v1/students/" + firstNimal + "/card"))).andExpect(status().isNotFound());
		mvc.perform(as(office, get("/api/v1/sessions/" + firstSession + "/attendance"))).andExpect(status().isNotFound());
		// The same number may be used here for another student.
		createClass();
		at(session, 10, 120);
		result(tap("04A32B19", firstSession), "NO_CLASS");
		result(tap("04A32B19"), "ARRIVED").andExpect(jsonPath("$.session.id").value(session));
		assertThat(count("attendance where institute_id = ?", first.getId())).isZero();
	}

	/** Moves the first date of a class to a time near now, in minutes. */
	private void at(long id, int start, int end) {
		jdbc.update("update class_session set starts_at = ?, ends_at = ? where id = ?", time(start), time(end), id);
	}

	private static String time(int minutes) {
		return LocalDateTime.now(ZoneId.of("Asia/Colombo")).plusMinutes(minutes).withNano(0).toString();
	}

	private long sessionOf(long classId, String start, String end, long hallId) throws Exception {
		addSlot(classId, DAY, start, end, hallId).andExpect(status().isCreated());
		return jdbc.queryForObject("select id from class_session where class_id = ? order by starts_at limit 1", Long.class, classId);
	}

	/** Near midnight the class may be on the day before. */
	private void beganEarlier() {
		jdbc.update("update enrolment set start_date = ? where institute_id = ?", TODAY.minusDays(2), institute.getId());
	}

	private long child(String name, String mobile, String card) throws Exception {
		return id(send("/students", """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10, "address": "Colombo",
				 "mobile": null, "consentGiven": true, "allowDuplicate": true, "cardNumber": %s,
				 "parents": [{"id": null, "fullName": "Parent", "mobile": "%s", "relationship": "MOTHER", "primary": true}]}"""
				.formatted(name, card, mobile)));
	}

	private String numberOf(long student) {
		return jdbc.queryForObject("select student_no from student where id = ?", String.class, student);
	}

	private ResultActions card(long student, String number) throws Exception {
		return mvc.perform(json(as(office, put("/api/v1/students/" + student + "/card")), "{\"number\": \"%s\"}".formatted(number)));
	}

	private ResultActions tap(String code) throws Exception {
		return tap(code, null);
	}

	private ResultActions tap(String code, Long sessionId) throws Exception {
		return send("/door/taps", "{\"code\": \"%s\", \"sessionId\": %s}".formatted(code, sessionId));
	}

	private static ResultActions result(ResultActions tapped, String expected) throws Exception {
		return tapped.andExpect(status().isOk()).andExpect(jsonPath("$.result").value(expected));
	}

	private ResultActions attendance(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/sessions/" + session + "/attendance")));
	}

	private List<String> messages(String type) {
		return jdbc.queryForList("select text from sms_message where institute_id = ? and event_type = ?", String.class,
				institute.getId(), type);
	}
}
