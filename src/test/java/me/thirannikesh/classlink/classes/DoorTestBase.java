package me.thirannikesh.classlink.classes;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.test.web.servlet.ResultActions;

/** Students with cards, and class dates near now. */
abstract class DoorTestBase extends ClassTestBase {

	/** Moves the first date of a class to a time near now, in minutes. */
	void at(long id, int start, int end) {
		jdbc.update("update class_session set starts_at = ?, ends_at = ? where id = ?", time(start), time(end), id);
	}

	static String time(int minutes) {
		return LocalDateTime.now(ZoneId.of("Asia/Colombo")).plusMinutes(minutes).withNano(0).toString();
	}

	long sessionOf(long classId, String start, String end, long hallId) throws Exception {
		addSlot(classId, DAY, start, end, hallId).andExpect(status().isCreated());
		return jdbc.queryForObject("select id from class_session where class_id = ? order by starts_at limit 1", Long.class, classId);
	}

	/** Near midnight the class may be on the day before. */
	void beganEarlier() {
		jdbc.update("update enrolment set start_date = ?, created_at = timestampadd(day, -2, created_at) where institute_id = ?",
				TODAY.minusDays(2), institute.getId());
	}

	long child(String name, String mobile, String card) throws Exception {
		return id(send("/students", """
				{"fullName": "%s", "dateOfBirth": "2012-05-14", "school": "Royal College", "grade": 10, "address": "Colombo",
				 "mobile": null, "consentGiven": true, "allowDuplicate": true, "cardNumber": %s,
				 "parents": [{"id": null, "fullName": "Parent", "mobile": "%s", "relationship": "MOTHER", "primary": true}]}"""
				.formatted(name, card, mobile)));
	}

	String numberOf(long student) {
		return jdbc.queryForObject("select student_no from student where id = ?", String.class, student);
	}

	ResultActions tap(String code) throws Exception {
		return tap(code, null);
	}

	ResultActions tap(String code, Long sessionId) throws Exception {
		return send("/door/taps", "{\"code\": \"%s\", \"sessionId\": %s}".formatted(code, sessionId));
	}

	static ResultActions result(ResultActions tapped, String expected) throws Exception {
		return tapped.andExpect(status().isOk()).andExpect(jsonPath("$.result").value(expected));
	}

	List<String> messages(String type) {
		return jdbc.queryForList("select text from sms_message where institute_id = ? and event_type = ?", String.class,
				institute.getId(), type);
	}
}
