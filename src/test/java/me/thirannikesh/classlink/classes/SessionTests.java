package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.service.classes.TimetableService;

/** Cancelling and moving class dates, their SMS, and the weekly timetable (CLS-9, CLS-10 and CLS-12). */
class SessionTests extends ClassTestBase {

	private static final LocalDate FIRST = TODAY.plusDays(1);

	@Autowired
	private TimetableService timetable;

	private long maths;
	private long slot;
	private long session;
	private String mother;

	@BeforeEach
	void createMaths() throws Exception {
		maths = newClass("Maths 10", teacher, 30);
		slot = read(addSlot(maths, DAY, "16:00", "18:00", hall), "$.slots[0].id");
		session = sessionOn(maths, FIRST);
		mother = randomMobile();
	}

	@Test
	void cancellingTellsEachStudentAndParentOnce() throws Exception {
		String own = randomMobile();
		long nimal = child("Nimal", own, mother, "SI");
		long sunil = child("Sunil", mother, mother, "SI");
		long left = child("Kamal", randomMobile(), randomMobile(), "EN");
		id(enrol(maths, nimal, false));
		id(enrol(maths, sunil, false));
		long ended = id(enrol(maths, left, false));
		send("/classes/" + maths + "/enrolments/" + ended + "/end", "{\"endDate\": \"%s\"}".formatted(TODAY))
				.andExpect(status().isOk());

		// Nimal has two numbers. Sunil shares one with the mother, who gets one message for each child.
		change("cancel/preview", cancelBody(0, "Teacher is ill")).andExpect(status().isOk())
				.andExpect(jsonPath("$.messages").value(3)).andExpect(jsonPath("$.text").value(
						"Test Institute: Maths 10 for Nimal on %s, 4.00 PM is cancelled. Reason: Teacher is ill"
								.formatted(ClassTestBase.shortDate(FIRST))));
		assertThat(messages("SESSION_CANCELLED")).isZero();
		change("cancel", cancelBody(0, " ")).andExpect(status().isBadRequest());

		change("cancel", cancelBody(0, "Teacher is ill")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		assertThat(messages("SESSION_CANCELLED")).isEqualTo(3);
		assertThat(jdbc.queryForList("select text from sms_message where institute_id = ? and recipient = ? "
				+ "and event_type = 'SESSION_CANCELLED'", String.class, institute.getId(), mother))
				.hasSize(2).allMatch(text -> text.contains("අවලංගුයි") && !text.contains("{"));
		assertThat(count("audit_log where institute_id = ? and action = 'SESSION_CANCELLED' and reason = 'Teacher is ill'",
				institute.getId())).isEqualTo(1);

		change("cancel", cancelBody(1, "Again")).andExpect(jsonPath("$.code").value("SESSION_CANCELLED"));
		change("move", moveBody(1, FIRST, "10:00", "12:00", hall)).andExpect(jsonPath("$.code").value("SESSION_CANCELLED"));
		assertThat(messages("SESSION_CANCELLED")).isEqualTo(3);
		timetable.createMissingSessions();
		assertThat(count("class_session where class_id = ? and planned_date = ?", maths, FIRST)).isEqualTo(1);

		// The hall is free again on that day.
		long science = newClass("Science 10", newTeacher(), 30);
		addSlot(science, DAY % 7 + 1, "16:00", "18:00", hall).andExpect(status().isCreated());
		move(sessionOn(science, FIRST.plusDays(1)), moveBody(0, FIRST, "16:00", "18:00", hall)).andExpect(status().isOk());
	}

	@Test
	void aMovedClassKeepsItsOriginalTimeAndCannotClash() throws Exception {
		id(enrol(maths, child("Nimal", null, mother, "EN"), false));
		LocalDate next = FIRST.plusDays(1);
		long science = newClass("Science 10", newTeacher(), 30);
		addSlot(science, DAY % 7 + 1, "10:00", "12:00", hall).andExpect(status().isCreated());
		long english = newClass("English 10", teacher, 30);
		long small = newHall("Small hall");
		addSlot(english, DAY % 7 + 1, "13:00", "15:00", small).andExpect(status().isCreated());

		change("move", moveBody(0, next, "11:00", "13:00", hall)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("HALL_BUSY"))
				.andExpect(jsonPath("$.details.className").value("Science 10"));
		change("move/preview", moveBody(0, next, "14:00", "16:00", hall)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TEACHER_BUSY"));
		change("move", moveBody(0, TODAY.minusDays(1), "10:00", "11:00", hall))
				.andExpect(jsonPath("$.code").value("TIME_IN_PAST"));
		change("move", moveBody(0, YearMonth.from(TODAY).plusMonths(2).atDay(1), "10:00", "11:00", hall))
				.andExpect(jsonPath("$.code").value("DATE_TOO_FAR"));
		change("move", moveBody(0, FIRST, "16:00", "18:00", hall)).andExpect(jsonPath("$.code").value("NOTHING_CHANGED"));
		change("move", moveBody(0, FIRST, "18:00", "16:00", hall)).andExpect(jsonPath("$.code").value("END_BEFORE_START"));
		assertThat(messages("SESSION_MOVED")).isZero();

		change("move", moveBody(0, next, "15:00", "17:00", small)).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("MOVED")).andExpect(jsonPath("$.startsAt").value(next + "T15:00:00"))
				.andExpect(jsonPath("$.originalStartsAt").value(FIRST + "T16:00:00"))
				.andExpect(jsonPath("$.originalHallName").value("Main hall"));
		change("move", moveBody(0, next, "15:00", "17:00", small)).andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
		assertThat(messages("SESSION_MOVED")).isEqualTo(1);
		change("move", moveBody(1, next, "17:00", "19:00", small)).andExpect(status().isOk())
				.andExpect(jsonPath("$.originalStartsAt").value(FIRST + "T16:00:00"));
		assertThat(messages("SESSION_MOVED")).isEqualTo(2);

		// A new weekly time cannot take the moved class's hall, and the daily job does not bring the old date back.
		addSlot(newClass("Art 10", newTeacher(), 30), DAY % 7 + 1, "18:00", "20:00", small)
				.andExpect(status().isConflict()).andExpect(jsonPath("$.details.className").value("Maths 10"));
		timetable.createMissingSessions();
		assertThat(count("class_session where class_id = ? and date(starts_at) = ?", maths, FIRST)).isZero();
	}

	@Test
	void aWeeklyChangeSendsOneMessageAndKeepsACancelledWeek() throws Exception {
		id(enrol(maths, child("Nimal", null, mother, "EN"), false));
		LocalDate cancelled = FIRST.plusDays(7);
		session = sessionOn(maths, cancelled);
		change("cancel", cancelBody(0, "Holiday")).andExpect(status().isOk());

		String path = "/api/v1/classes/" + maths + "/slots/" + slot;
		mvc.perform(json(as(office, put(path)), slot(DAY, "08:00", "10:00", hall, TODAY))).andExpect(status().isOk())
				.andExpect(jsonPath("$.slots.length()").value(1));
		timetable.createMissingSessions();
		assertThat(jdbc.queryForList("select concat(status, ' ', time_format(starts_at, '%H:%i')) from class_session "
				+ "where class_id = ? order by starts_at limit 3", String.class, maths))
				.containsExactly("SCHEDULED 08:00", "CANCELLED 16:00", "SCHEDULED 08:00");
		assertThat(count("timetable_slot where class_id = ?", maths)).isEqualTo(1);
		assertThat(messages("TIMETABLE_CHANGED")).isEqualTo(1);
		assertThat(text("TIMETABLE_CHANGED")).contains("8.00 AM", "4.00 PM").doesNotContain("{");

		long second = read(addSlot(maths, DAY % 7 + 1, "08:00", "10:00", hall), "$.slots[?(@.dayOfWeek == %d)].id"
				.formatted(DAY % 7 + 1), 0);
		assertThat(messages("TIMETABLE_ADDED")).isEqualTo(1);
		mvc.perform(as(office, delete("/api/v1/classes/" + maths + "/slots/" + second).param("from", TODAY.toString())))
				.andExpect(status().isOk()).andExpect(jsonPath("$.slots.length()").value(1));
		assertThat(messages("TIMETABLE_ENDED")).isEqualTo(1);
		assertThat(text("TIMETABLE_ENDED")).doesNotContain("{");
	}

	@Test
	void aMovedWeekGetsNoSecondClassWhenTheWeekdayChanges() throws Exception {
		// Next week's Monday class is moved to Friday. The weekly day then changes to Thursday, from that Tuesday.
		LocalDate monday = TODAY.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		long science = newClass("Science 10", newTeacher(), 30);
		long weekly = read(addSlot(science, 1, "06:00", "07:00", hall), "$.slots[0].id");
		move(sessionOn(science, monday), moveBody(0, monday.plusDays(4), "06:00", "07:00", hall)).andExpect(status().isOk());
		changeSlot(science, weekly, slot(4, "06:00", "07:00", hall, monday.plusDays(1))).andExpect(status().isOk());
		timetable.createMissingSessions();
		assertThat(jdbc.queryForList("select cast(date(starts_at) as char) from class_session where class_id = ? "
				+ "and starts_at >= ? order by starts_at limit 2", String.class, science, monday.toString()))
				.containsExactly(monday.plusDays(4).toString(), monday.plusDays(10).toString());
	}

	@Test
	void todaysClassIsKeptWhenTheNewTimeHasPassed() throws Exception {
		int today = TODAY.getDayOfWeek().getValue();
		long science = newClass("Science 10", newTeacher(), 30);
		long weekly = read(addSlot(science, today, "23:58", "23:59", hall), "$.slots[0].id");
		changeSlot(science, weekly, slot(today, "00:00", "00:01", hall, TODAY)).andExpect(status().isOk());
		assertThat(jdbc.queryForList("select time_format(starts_at, '%H:%i') from class_session where class_id = ? "
				+ "order by starts_at limit 2", String.class, science)).containsExactly("23:58", "00:00");
	}

	@Test
	void anUnchangedOrTooEarlyChangeDoesNotDoubleTheClass() throws Exception {
		id(enrol(maths, child("Nimal", null, mother, "EN"), false));
		changeSlot(maths, slot, slot(DAY, "16:00", "18:00", hall, TODAY)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("NOTHING_CHANGED"));
		assertThat(messages("TIMETABLE_CHANGED")).isZero();

		changeSlot(maths, slot, slot(DAY, "08:00", "10:00", hall, TODAY.plusDays(8))).andExpect(status().isOk());
		long later = jdbc.queryForObject("select max(id) from timetable_slot where class_id = ?", Long.class, maths);
		changeSlot(maths, later, slot(DAY, "11:00", "12:00", hall, TODAY)).andExpect(status().isOk());
		assertThat(jdbc.queryForList("select time_format(starts_at, '%H:%i') from class_session where class_id = ? "
				+ "order by starts_at limit 2", String.class, maths)).containsExactly("16:00", "11:00");
	}

	@Test
	void aClassMovedBackFollowsTheWeeklyTimeAgain() throws Exception {
		change("move", moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(jsonPath("$.status").value("MOVED"));
		change("move", moveBody(1, FIRST, "16:00", "18:00", hall)).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SCHEDULED")).andExpect(jsonPath("$.originalStartsAt").isEmpty())
				.andExpect(jsonPath("$.reason").isEmpty());
		assertThat(count("audit_log where institute_id = ? and action = 'SESSION_MOVED'", institute.getId())).isEqualTo(2);
	}

	@Test
	void closingAClassRemovesItsMovedClassesButKeepsCancelledOnes() throws Exception {
		change("move", moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(status().isOk());
		session = sessionOn(maths, FIRST.plusDays(7));
		change("cancel", cancelBody(0, "Holiday")).andExpect(status().isOk());
		mvc.perform(json(as(office, patch("/api/v1/classes/" + maths)),
				classBody(0, "Maths 10", teacher, "2000", 30, TODAY, "INACTIVE"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.slots.length()").value(0));
		assertThat(jdbc.queryForList("select status from class_session where class_id = ?", String.class, maths))
				.containsExactly("CANCELLED");
	}

	@Test
	void aBusyTeacherCannotTakeAClassThatWasMoved() throws Exception {
		LocalDate next = FIRST.plusDays(1);
		long other = newTeacher();
		addSlot(newClass("Science 10", other, 30), DAY % 7 + 1, "10:00", "12:00", newHall("Small hall"));
		change("move", moveBody(0, next, "11:00", "13:00", hall)).andExpect(status().isOk());
		mvc.perform(json(as(office, patch("/api/v1/classes/" + maths)),
				classBody(0, "Maths 10", other, "2000", 30, TODAY, "ACTIVE"))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TEACHER_BUSY"));
	}

	@Test
	void teachersSeeAndChangeOnlyTheirOwnClasses() throws Exception {
		long other = newTeacher();
		String owner = tokenOf(institute, teacher);
		String stranger = tokenOf(institute, other);
		week(owner, FIRST, null).andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].className").value("Maths 10"));
		week(stranger, FIRST, null).andExpect(jsonPath("$.length()").value(0));

		office = stranger;
		for (String action : List.of("cancel", "cancel/preview")) {
			change(action, cancelBody(0, "X")).andExpect(status().isNotFound());
		}
		for (String action : List.of("move", "move/preview")) {
			change(action, moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(status().isNotFound());
		}
		office = owner;
		change("move", moveBody(0, FIRST.plusDays(7), "10:00", "12:00", hall)).andExpect(status().isOk());
		// It is shown in both weeks: where it was, and where it is now.
		week(owner, FIRST, null).andExpect(jsonPath("$[0].status").value("MOVED"));
		week(owner, FIRST.plusDays(7), null).andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void studentsAndParentsSeeOnlyTheirOwnTimetable() throws Exception {
		long nimal = child("Nimal", null, mother, "EN");
		long sunil = child("Sunil", null, mother, "EN");
		long stranger = child("Kamal", null, randomMobile(), "EN");
		id(enrol(maths, nimal, false));
		send("/classes/" + maths + "/enrolments",
				"{\"studentId\": %d, \"startDate\": \"%s\"}".formatted(sunil, FIRST.plusDays(2))).andExpect(status().isCreated());

		String student = tokenOf(institute, userOf("student", nimal));
		week(student, FIRST, null).andExpect(jsonPath("$.length()").value(1));
		// A student cannot ask for someone else, and sees nothing from before joining.
		week(student, FIRST, sunil).andExpect(jsonPath("$.length()").value(1));
		String parent = tokenOf(institute, jdbc.queryForObject(
				"select user_id from parent where institute_id = ? and mobile = ?", Long.class, institute.getId(), mother));
		mvc.perform(as(parent, get("/api/v1/me/children"))).andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].fullName").value("Nimal"));
		week(parent, FIRST, nimal).andExpect(jsonPath("$.length()").value(1));
		week(parent, FIRST, sunil).andExpect(jsonPath("$.length()").value(0));
		week(parent, FIRST.plusDays(7), sunil).andExpect(jsonPath("$.length()").value(1));
		week(parent, FIRST, stranger).andExpect(status().isNotFound());
		week(parent, FIRST, null).andExpect(status().isNotFound());

		for (String token : List.of(student, parent)) {
			office = token;
			change("cancel", cancelBody(0, "X")).andExpect(status().isForbidden());
			change("cancel/preview", cancelBody(0, "X")).andExpect(status().isForbidden());
			change("move", moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(status().isForbidden());
			change("move/preview", moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(status().isForbidden());
		}
		mvc.perform(as(student, get("/api/v1/me/children"))).andExpect(status().isForbidden());
		week(tokenFor(institute, Role.OFFICE), FIRST, null).andExpect(status().isForbidden());
	}

	@Test
	void anotherInstituteCannotSeeOrChangeAClassDate() throws Exception {
		long firstHall = hall;
		long nimal = child("Nimal", null, mother, "EN");
		long firstSession = session;
		use(newInstitute());
		child("Sunil", null, mother, "EN");
		change("cancel", cancelBody(0, "X")).andExpect(status().isNotFound());
		change("cancel/preview", cancelBody(0, "X")).andExpect(status().isNotFound());
		change("move", moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(status().isNotFound());
		change("move/preview", moveBody(0, FIRST, "10:00", "12:00", hall)).andExpect(status().isNotFound());
		// The same mobile number in two institutes is two different parents.
		String parent = tokenOf(institute, jdbc.queryForObject(
				"select user_id from parent where institute_id = ? and mobile = ?", Long.class, institute.getId(), mother));
		mvc.perform(as(parent, get("/api/v1/me/children"))).andExpect(jsonPath("$.length()").value(1));
		week(parent, FIRST, nimal).andExpect(status().isNotFound());

		long own = newClass("Maths 10", teacher, 30);
		addSlot(own, DAY, "16:00", "18:00", hall).andExpect(status().isCreated());
		week(tokenOf(institute, teacher), FIRST, null).andExpect(jsonPath("$.length()").value(1));
		move(sessionOn(own, FIRST), moveBody(0, FIRST, "10:00", "12:00", firstHall)).andExpect(status().isNotFound());
		assertThat(count("class_session where id = ? and status = 'SCHEDULED'", firstSession)).isEqualTo(1);
	}

	private long child(String name, String mobile, String parentMobile, String language) throws Exception {
		return id(send("/students", """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": %s, "consentGiven": true, "allowDuplicate": true, "language": "%s", "parents": [
				 {"fullName": "Parent %s", "mobile": "%s", "relationship": "MOTHER", "primary": true, "language": "%s"}]}"""
				.formatted(name, mobile == null ? "null" : '"' + mobile + '"', language, parentMobile, parentMobile,
						language)));
	}

	private long userOf(String table, long id) {
		return jdbc.queryForObject("select user_id from " + table + " where id = ?", Long.class, id);
	}

	private long sessionOn(long classId, LocalDate date) {
		return jdbc.queryForObject("select id from class_session where class_id = ? and planned_date = ?", Long.class,
				classId, date.toString());
	}

	private static String cancelBody(int version, String reason) {
		return "{\"version\": %d, \"reason\": \"%s\"}".formatted(version, reason);
	}

	private static String moveBody(int version, LocalDate date, String start, String end, long hallId) {
		return """
				{"version": %d, "date": "%s", "startTime": "%s", "endTime": "%s", "hallId": %d, "reason": "Exam"}"""
				.formatted(version, date, start, end, hallId);
	}

	private ResultActions change(String action, String body) throws Exception {
		return send("/sessions/" + session + "/" + action, body);
	}

	private ResultActions move(long sessionId, String body) throws Exception {
		return mvc.perform(json(as(office, post("/api/v1/sessions/" + sessionId + "/move")), body));
	}

	private ResultActions week(String token, LocalDate from, Long studentId) throws Exception {
		var request = as(token, get("/api/v1/me/timetable")).param("from", from.toString());
		return mvc.perform(studentId == null ? request : request.param("studentId", studentId.toString()));
	}

	private ResultActions changeSlot(long classId, long slotId, String body) throws Exception {
		return mvc.perform(json(as(office, put("/api/v1/classes/" + classId + "/slots/" + slotId)), body));
	}

	private int messages(String type) {
		return count("sms_message where institute_id = ? and event_type = ?", institute.getId(), type);
	}

	private String text(String type) {
		return jdbc.queryForObject("select text from sms_message where institute_id = ? and event_type = ?", String.class,
				institute.getId(), type);
	}

	private static long read(ResultActions result, String path, int index) throws Exception {
		List<Number> found = JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
		return found.get(index).longValue();
	}
}
