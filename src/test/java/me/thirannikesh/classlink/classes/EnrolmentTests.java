package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** Students in classes (CLS-5, CLS-7, CLS-8 and STU-5). */
class EnrolmentTests extends ClassTestBase {

	@Test
	void aFullClassIsRefusedUntilSomeoneLeaves() throws Exception {
		long id = newClass("Maths 10", teacher, 1);
		long nimal = newStudent("Nimal");
		long sunil = newStudent("Sunil");
		long enrolment = id(enrol(id, nimal, false));
		enrol(id, nimal, false).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_ENROLLED"));
		enrol(id, sunil, false).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLASS_FULL"))
				.andExpect(jsonPath("$.details.className").value("Maths 10"));

		end(id, enrolment, TODAY.minusDays(1)).andExpect(jsonPath("$.code").value("DATE_IN_PAST"));
		end(id, enrolment, TODAY).andExpect(status().isOk());
		end(id, enrolment, TODAY.plusDays(5)).andExpect(jsonPath("$.code").value("ENROLMENT_ENDED"));
		enrol(id, sunil, false).andExpect(status().isCreated());

		// The ended enrolment is kept, and both changes are in the audit log.
		mvc.perform(as(office, get("/api/v1/classes/" + id + "/enrolments"))).andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].studentName").value("Sunil"));
		mvc.perform(as(office, get("/api/v1/classes/" + id + "/enrolments").param("ended", "true")))
				.andExpect(jsonPath("$.items[0].studentName").value("Nimal"));
		assertThat(audited("ENROLMENT_STARTED")).isEqualTo(2);
		assertThat(audited("ENROLMENT_ENDED")).isEqualTo(1);
	}

	@Test
	void aPlaceCancelledBeforeItsStartFreesTheSeatAtOnce() throws Exception {
		long id = newClass("Maths 10", teacher, 1);
		long nimal = newStudent("Nimal");
		LocalDate start = TODAY.plusDays(9);
		long enrolment = id(send("/classes/" + id + "/enrolments",
				"{\"studentId\": %d, \"startDate\": \"%s\"}".formatted(nimal, start)));
		end(id, enrolment, start).andExpect(status().isOk());
		end(id, enrolment, start).andExpect(status().isOk());

		mvc.perform(as(office, get("/api/v1/classes/" + id))).andExpect(jsonPath("$.enrolled").value(0));
		mvc.perform(as(office, get("/api/v1/students").param("classId", String.valueOf(id))))
				.andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(as(office, get("/api/v1/classes/" + id + "/enrolments").param("ended", "true")))
				.andExpect(jsonPath("$.totalItems").value(1));
		enrol(id, nimal, false).andExpect(status().isCreated());
		mvc.perform(as(office, get("/api/v1/classes/" + id + "/enrolments"))).andExpect(jsonPath("$.totalItems").value(1));
		assertThat(audited("ENROLMENT_ENDED")).isEqualTo(1);
	}

	@Test
	void anEarlierEndDateIsAuditedWithTheOldOne() throws Exception {
		long id = newClass("Maths 10", teacher, 1);
		long enrolment = id(enrol(id, newStudent("Nimal"), false));
		end(id, enrolment, TODAY.plusDays(20)).andExpect(status().isOk());
		end(id, enrolment, TODAY.plusDays(5)).andExpect(status().isOk());
		assertThat(jdbc.queryForObject("select concat(old_values->>'$.endDate', ' ', new_values->>'$.endDate') from audit_log "
				+ "where institute_id = ? and old_values->>'$.endDate' is not null", String.class, institute.getId()))
				.isEqualTo(TODAY.plusDays(20) + " " + TODAY.plusDays(5));
	}

	@Test
	void theLastSeatIsGivenOnlyOnce() throws Exception {
		long id = newClass("Maths 10", teacher, 2);
		List<Long> all = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			all.add(newStudent("Student " + i));
		}
		List<Integer> results = all.parallelStream().map(student -> {
			try {
				return enrol(id, student, false).andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(results).containsExactlyInAnyOrder(201, 201, 409, 409, 409, 409);
	}

	@Test
	void aStudentShowsTheirClassesAndHalls() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		addSlot(maths, DAY, "16:00", "18:00", hall).andExpect(status().isCreated());
		long science = newClass("Science 10", newTeacher(), 30);
		long nimal = newStudent("Nimal");
		long amara = newStudent("Amara");
		enrol(science, nimal, false).andExpect(status().isCreated());
		long enrolment = id(enrol(maths, nimal, false));

		mvc.perform(as(office, get("/api/v1/students"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.items[?(@.id == " + nimal + ")].classes[*].className", contains("Maths 10", "Science 10")))
				.andExpect(jsonPath("$.items[?(@.id == " + nimal + ")].classes[*].slots[*].hallName", contains("Main hall")))
				.andExpect(jsonPath("$.items[?(@.id == " + amara + ")].classes[*]", empty()));
		end(maths, enrolment, TODAY).andExpect(status().isOk());
		mvc.perform(as(office, get("/api/v1/students/" + nimal)))
				.andExpect(jsonPath("$.classes[*].className", contains("Science 10")));

		// The same page of another institute has none of this.
		use(newInstitute());
		newStudent("Other");
		mvc.perform(as(office, get("/api/v1/students"))).andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].classes.length()").value(0));
	}

	@Test
	void overlappingClassesNeedConfirmation() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		addSlot(maths, DAY, "16:00", "18:00", hall).andExpect(status().isCreated());
		long science = newClass("Science 10", newTeacher(), 30);
		addSlot(science, DAY, "17:00", "19:00", newHall("Small hall")).andExpect(status().isCreated());
		long nimal = newStudent("Nimal");
		id(enrol(maths, nimal, false));

		enrol(science, nimal, false).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TIMETABLE_OVERLAP"))
				.andExpect(jsonPath("$.details.className").value("Maths 10"));
		enrol(science, nimal, true).andExpect(status().isCreated());
	}

	@Test
	void classesCanBeChosenDuringRegistration() throws Exception {
		long maths = newClass("Maths 10", teacher, 30);
		long science = newClass("Science 10", newTeacher(), 1);
		String both = "\"allowOverlap\": false, \"classIds\": [%d, %d]".formatted(maths, science);
		register("Nimal", both).andExpect(status().isCreated());
		assertThat(count("enrolment where institute_id = ?", institute.getId())).isEqualTo(2);

		// When one class is full, nothing at all is saved.
		register("Sunil", both).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLASS_FULL"));
		assertThat(count("student where institute_id = ?", institute.getId())).isEqualTo(1);
		assertThat(count("enrolment where institute_id = ?", institute.getId())).isEqualTo(2);
		mvc.perform(as(office, get("/api/v1/students").param("classId", String.valueOf(maths))))
				.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void aStudentWhoLeavesGivesUpTheirSeats() throws Exception {
		long id = newClass("Maths 10", teacher, 1);
		long nimal = newStudent("Nimal");
		id(enrol(id, nimal, false));
		mvc.perform(json(as(office, patch("/api/v1/students/" + nimal)), """
				{"version": 0, "fullName": "Nimal", "dateOfBirth": "2000-05-14", "school": "Royal College", "grade": 10,
				 "address": "Colombo", "mobile": "0712222222", "parents": [], "status": "INACTIVE"}"""))
				.andExpect(status().isOk());

		assertThat(audited("ENROLMENT_ENDED")).isEqualTo(1);
		enrol(id, nimal, false).andExpect(jsonPath("$.code").value("STUDENT_INACTIVE"));
		enrol(id, newStudent("Sunil"), false).andExpect(status().isCreated());
	}

	@Test
	void anEnrolmentStartsWithTheClassAtTheEarliest() throws Exception {
		LocalDate opening = TODAY.plusDays(10);
		long id = id(send("/classes", classBody(0, "Maths 10", teacher, "2000", 30, opening, "ACTIVE")));
		enrol(id, newStudent("Nimal"), false).andExpect(jsonPath("$.startDate").value(opening.toString()));
		send("/classes/" + id + "/enrolments",
				"{\"studentId\": %d, \"startDate\": \"%s\"}".formatted(newStudent("Sunil"), TODAY.minusDays(1)))
				.andExpect(jsonPath("$.code").value("DATE_IN_PAST"));
	}

	@Test
	void anotherInstituteCannotEnrolOrEnd() throws Exception {
		long firstClass = newClass("Maths 10", teacher, 30);
		long firstStudent = newStudent("Nimal");
		long enrolment = id(enrol(firstClass, firstStudent, false));

		use(newInstitute());
		long ownClass = newClass("Maths 10", teacher, 30);
		long ownStudent = newStudent("Sunil");
		enrol(firstClass, ownStudent, false).andExpect(status().isNotFound());
		enrol(ownClass, firstStudent, false).andExpect(status().isNotFound());
		end(firstClass, enrolment, TODAY).andExpect(status().isNotFound());
		end(ownClass, enrolment, TODAY).andExpect(status().isNotFound());
		mvc.perform(as(office, get("/api/v1/classes/" + firstClass + "/enrolments"))).andExpect(status().isNotFound());
		register("Kamal", "\"classIds\": [%d]".formatted(firstClass)).andExpect(status().isNotFound());
		mvc.perform(as(office, get("/api/v1/students").param("classId", String.valueOf(firstClass))))
				.andExpect(jsonPath("$.totalItems").value(0));
		assertThat(count("enrolment where id = ? and end_date is null", enrolment)).isEqualTo(1);
	}

	private ResultActions end(long classId, long enrolmentId, LocalDate date) throws Exception {
		return send("/classes/" + classId + "/enrolments/" + enrolmentId + "/end", "{\"endDate\": \"%s\"}".formatted(date));
	}

	private int audited(String action) {
		return count("audit_log where institute_id = ? and action = ?", institute.getId(), action);
	}
}
