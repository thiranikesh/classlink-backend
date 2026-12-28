package me.thirannikesh.classlink.classes;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.IntegrationTest;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;

/** An institute with an office login, one hall and one teacher. */
abstract class ClassTestBase extends IntegrationTest {

	static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));
	/** Tomorrow, so that the first class date is never already over. */
	static final int DAY = TODAY.plusDays(1).getDayOfWeek().getValue();

	Institute institute;
	String office;
	long hall;
	long teacher;

	@BeforeEach
	void createInstitute() throws Exception {
		use(newInstitute());
	}

	void use(Institute chosen) throws Exception {
		institute = chosen;
		office = tokenFor(institute, Role.OFFICE);
		hall = newHall("Main hall");
		teacher = newTeacher();
	}

	long newTeacher() {
		return newUser(institute, Role.TEACHER, UUID.randomUUID() + "@example.com").getId();
	}

	long newHall(String name) throws Exception {
		return id(send("/halls", "{\"name\": \"%s\", \"capacity\": 50}".formatted(name)));
	}

	long newClass(String name, long teacherId, int capacity) throws Exception {
		return id(send("/classes", classBody(0, name, teacherId, "2000", capacity, TODAY, "ACTIVE")));
	}

	static String classBody(int version, String name, long teacherId, String fee, int capacity, LocalDate start,
			String status) {
		return """
				{"version": %d, "name": "%s", "subject": "Maths", "grade": 10, "medium": "SINHALA", "teacherId": %d,
				 "monthlyFee": %s, "capacity": %d, "startDate": "%s", "status": "%s"}"""
				.formatted(version, name, teacherId, fee, capacity, start, status);
	}

	static String slot(int day, String start, String end, long hallId, LocalDate from) {
		return """
				{"dayOfWeek": %d, "startTime": "%s", "endTime": "%s", "hallId": %d, "from": "%s"}"""
				.formatted(day, start, end, hallId, from);
	}

	ResultActions addSlot(long classId, int day, String start, String end, long hallId) throws Exception {
		return send("/classes/" + classId + "/slots", slot(day, start, end, hallId, TODAY));
	}

	ResultActions register(String name, String extra) throws Exception {
		return send("/students", """
				{"fullName": "%s", "dateOfBirth": "2000-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": "0712222222", "parents": [], "consentGiven": true,
				 "allowDuplicate": true, %s}""".formatted(name, extra));
	}

	long newStudent(String name) throws Exception {
		return id(register(name, "\"allowOverlap\": false"));
	}

	ResultActions enrol(long classId, long studentId, boolean allowOverlap) throws Exception {
		return send("/classes/" + classId + "/enrolments",
				"{\"studentId\": %d, \"allowOverlap\": %b}".formatted(studentId, allowOverlap));
	}

	ResultActions send(String path, String body) throws Exception {
		return mvc.perform(json(as(office, post("/api/v1" + path)), body));
	}

	static long id(ResultActions result) throws Exception {
		return read(result.andExpect(status().isCreated()), "$.id");
	}

	static long read(ResultActions result, String path) throws Exception {
		return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), path)).longValue();
	}

	/** As dates are written in SMS. */
	static String shortDate(LocalDate date) {
		return DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH).format(date);
	}

	int count(String sql, Object... values) {
		return jdbc.queryForObject("select count(*) from " + sql, Integer.class, values);
	}
}
