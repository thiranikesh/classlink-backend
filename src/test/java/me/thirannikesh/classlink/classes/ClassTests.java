package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.service.classes.TimetableService;

/** Halls, classes, weekly times and class dates (CLS-1 to CLS-4 and CLS-6). */
class ClassTests extends ClassTestBase {

	@Autowired
	private TimetableService timetable;

	@Test
	void hallNamesAreUniqueWithinAnInstitute() throws Exception {
		send("/halls", "{\"name\": \"main HALL\", \"capacity\": 10}").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("HALL_NAME_TAKEN"));
		String change = "{\"version\": 0, \"name\": \"Hall A\", \"capacity\": 60}";
		mvc.perform(json(as(office, patch("/api/v1/halls/" + hall)), change)).andExpect(status().isOk())
				.andExpect(jsonPath("$.capacity").value(60));
		mvc.perform(json(as(office, patch("/api/v1/halls/" + hall)), change)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
	}

	@Test
	void aWeeklyTimeCreatesDatesToTheEndOfNextMonthInLocalTime() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		addSlot(id, DAY, "16:00", "18:30", hall).andExpect(status().isCreated())
				.andExpect(jsonPath("$.slots[0].hallName").value("Main hall"))
				.andExpect(jsonPath("$.slots[0].startTime").value("16:00:00"));

		LocalDate last = YearMonth.from(TODAY).plusMonths(1).atEndOfMonth();
		List<LocalDate> expected = TODAY.datesUntil(last.plusDays(1))
				.filter(date -> date.getDayOfWeek().getValue() == DAY).toList();
		assertThat(dates(id)).isEqualTo(expected);
		// Read as text, so that no time zone conversion can hide a wrong value.
		assertThat(jdbc.queryForObject("select concat(min(starts_at), ' ', min(ends_at)) from class_session where class_id = ?",
				String.class, id)).contains(expected.get(0) + " 16:00:00", expected.get(0) + " 18:30:00");
		assertThat(jdbc.queryForObject("select cast(start_time as char) from timetable_slot where class_id = ?",
				String.class, id)).startsWith("16:00:00");
		mvc.perform(as(office, get("/api/v1/classes/" + id + "/sessions"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(expected.size()))
				.andExpect(jsonPath("$.items[0].startsAt").value(expected.get(0) + "T16:00:00"));

		// The daily job adds only what is missing.
		jdbc.update("delete from class_session where class_id = ? and planned_date = ?", id, expected.get(1));
		timetable.createMissingSessions();
		timetable.createMissingSessions();
		assertThat(dates(id)).isEqualTo(expected);
	}

	@Test
	void classesThatAreOverAreNotUpcoming() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		addSlot(id, DAY, "16:00", "18:00", hall);
		int all = dates(id).size();
		LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Colombo"));
		for (int minutes : new int[] { -1, 1 }) {
			jdbc.update("update class_session set starts_at = ?, ends_at = ? where class_id = ? order by planned_date limit 1",
					now.minusHours(2).toString(), now.plusMinutes(minutes).toString(), id);
			mvc.perform(as(office, get("/api/v1/classes/" + id + "/sessions")))
					.andExpect(jsonPath("$.totalItems").value(minutes < 0 ? all - 1 : all));
		}
	}

	@Test
	void aBusyHallOrTeacherIsRefusedAndTheClashIsNamed() throws Exception {
		long first = newClass("Maths 10", teacher, 30);
		addSlot(first, DAY, "16:00", "18:00", hall).andExpect(status().isCreated());
		long second = newClass("Science 10", newTeacher(), 30);
		addSlot(second, DAY, "17:00", "19:00", hall).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("HALL_BUSY"))
				.andExpect(jsonPath("$.details.className").value("Maths 10"))
				.andExpect(jsonPath("$.details.hall").value("Main hall"))
				.andExpect(jsonPath("$.details.day").value(DAY)).andExpect(jsonPath("$.details.start").value("16:00"));
		// One class may start when another ends, or run on another day.
		addSlot(second, DAY, "18:00", "19:00", hall).andExpect(status().isCreated());
		addSlot(second, DAY % 7 + 1, "16:00", "18:00", hall).andExpect(status().isCreated());

		long sameTeacher = newClass("Maths 11", teacher, 30);
		long otherHall = newHall("Small hall");
		addSlot(sameTeacher, DAY, "15:00", "16:30", otherHall).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TEACHER_BUSY"));
		addSlot(sameTeacher, DAY, "15:00", "15:00", otherHall).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("END_BEFORE_START"));

		// Giving a class to a teacher who is busy at its time is refused too.
		long third = newClass("English 10", newTeacher(), 30);
		addSlot(third, DAY, "16:30", "17:30", otherHall).andExpect(status().isCreated());
		update(third, classBody(0, "English 10", teacher, "2000", 30, TODAY, "ACTIVE")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TEACHER_BUSY"));
	}

	@Test
	void onlyOneOfTwoSimultaneousBookingsGetsTheHall() throws Exception {
		List<Long> ids = List.of(newClass("A", newTeacher(), 30), newClass("B", newTeacher(), 30),
				newClass("C", newTeacher(), 30), newClass("D", newTeacher(), 30));
		List<Integer> results = ids.parallelStream().map(id -> {
			try {
				return addSlot(id, DAY, "16:00", "18:00", hall).andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(results).containsExactlyInAnyOrder(201, 409, 409, 409);
	}

	@Test
	void aChangedTimeAppliesFromTheChosenDate() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		long slot = read(addSlot(id, DAY, "16:00", "18:00", hall), "$.slots[0].id");
		LocalDate from = TODAY.plusDays(8);
		String path = "/api/v1/classes/" + id + "/slots/" + slot;

		mvc.perform(json(as(office, put(path)), slot(DAY, "08:00", "10:00", hall, TODAY.minusDays(1))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DATE_IN_PAST"));
		mvc.perform(json(as(office, put(path)), slot(DAY, "08:00", "10:00", hall, from))).andExpect(status().isOk())
				.andExpect(jsonPath("$.slots.length()").value(2));
		assertThat(jdbc.queryForList("select time_format(starts_at, '%H:%i') from class_session where class_id = ? "
				+ "order by starts_at limit 2", String.class, id)).containsExactly("16:00", "08:00");
		assertThat(dates(id)).doesNotHaveDuplicates();
		mvc.perform(json(as(office, put(path)), slot(DAY, "08:00", "10:00", hall, from))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_ENDED"));

		// The old time still holds the hall until the change.
		long other = newClass("Science 10", newTeacher(), 30);
		addSlot(other, DAY, "16:00", "18:00", hall).andExpect(jsonPath("$.code").value("HALL_BUSY"));
		send("/classes/" + other + "/slots", slot(DAY, "16:00", "18:00", hall, from)).andExpect(status().isCreated());
	}

	@Test
	void changingATimeTwiceKeepsItsPlannedEnd() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		long slot = read(addSlot(id, DAY, "16:00", "18:00", hall), "$.slots[0].id");
		String path = "/api/v1/classes/" + id + "/slots/" + slot;
		mvc.perform(json(as(office, put(path)), slot(DAY, "08:00", "10:00", hall, TODAY.plusDays(15))))
				.andExpect(status().isOk());
		// The new time overlaps the second one, but ends before that one begins.
		mvc.perform(json(as(office, put(path)), slot(DAY, "09:00", "11:00", hall, TODAY.plusDays(8))))
				.andExpect(status().isOk()).andExpect(jsonPath("$.slots.length()").value(3));
		assertThat(jdbc.queryForList("select time_format(starts_at, '%H:%i') from class_session where class_id = ? "
				+ "order by starts_at limit 3", String.class, id)).containsExactly("16:00", "09:00", "08:00");
		assertThat(dates(id)).doesNotHaveDuplicates();
	}

	@Test
	void aClassThatStartedTodayIsKept() throws Exception {
		int today = TODAY.getDayOfWeek().getValue();
		long id = newClass("Maths 10", teacher, 30);
		long slot = read(addSlot(id, today, "00:00", "23:59", hall), "$.slots[0].id");
		assertThat(dates(id)).startsWith(TODAY);

		mvc.perform(json(as(office, put("/api/v1/classes/" + id + "/slots/" + slot)),
				slot(today, "00:00", "23:00", hall, TODAY))).andExpect(status().isOk());
		assertThat(dates(id)).startsWith(TODAY, TODAY.plusDays(7)).doesNotHaveDuplicates();
		assertThat(jdbc.queryForList("select time_format(ends_at, '%H:%i') from class_session where class_id = ? "
				+ "order by starts_at limit 2", String.class, id)).containsExactly("23:59", "23:00");
		update(id, classBody(0, "Maths 10", teacher, "2000", 30, TODAY, "INACTIVE")).andExpect(status().isOk());
		assertThat(dates(id)).containsExactly(TODAY);

		// A time that is already over today starts next week.
		long late = newClass("Science 10", newTeacher(), 30);
		addSlot(late, today, "00:00", "00:01", newHall("Small hall")).andExpect(status().isCreated());
		assertThat(dates(late)).startsWith(TODAY.plusDays(7));
	}

	@Test
	void aRefusedChangeKeepsTheOldTime() throws Exception {
		long busy = newClass("Science 10", newTeacher(), 30);
		addSlot(busy, DAY, "08:00", "10:00", hall).andExpect(status().isCreated());
		long id = newClass("Maths 10", teacher, 30);
		long slot = read(addSlot(id, DAY, "16:00", "18:00", hall), "$.slots[0].id");
		List<LocalDate> before = dates(id);

		mvc.perform(json(as(office, put("/api/v1/classes/" + id + "/slots/" + slot)),
				slot(DAY, "09:00", "11:00", hall, TODAY))).andExpect(status().isConflict());
		assertThat(dates(id)).isEqualTo(before);
		mvc.perform(as(office, delete("/api/v1/classes/" + id + "/slots/" + slot).param("from", TODAY.toString())))
				.andExpect(status().isOk()).andExpect(jsonPath("$.slots.length()").value(0));
		assertThat(dates(id)).isEmpty();
	}

	@Test
	void feeChangesAreAuditedAndClosingEndsEverything() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		addSlot(id, DAY, "16:00", "18:00", hall);
		enrol(id, newStudent("Nimal"), false).andExpect(status().isCreated());

		update(id, classBody(0, "Maths 10", teacher, "2500.50", 30, TODAY, "ACTIVE")).andExpect(status().isOk())
				.andExpect(jsonPath("$.monthlyFee").value(2500.50)).andExpect(jsonPath("$.enrolled").value(1));
		assertThat(jdbc.queryForObject("select concat(old_values->>'$.monthlyFee', ' ', new_values->>'$.monthlyFee') "
				+ "from audit_log where institute_id = ? and action = 'CLASS_FEE_CHANGED'", String.class,
				institute.getId())).isEqualTo("2000.0 2500.5");
		update(id, classBody(1, "Maths 10", teacher, "2500.50", 30, TODAY.plusDays(3), "ACTIVE"))
				.andExpect(jsonPath("$.code").value("START_DATE_FIXED"));

		update(id, classBody(1, "Maths 10", teacher, "2500.50", 30, TODAY, "INACTIVE")).andExpect(status().isOk())
				.andExpect(jsonPath("$.enrolled").value(0)).andExpect(jsonPath("$.slots.length()").value(0));
		assertThat(dates(id)).isEmpty();
		assertThat(count("audit_log where institute_id = ? and action = 'ENROLMENT_ENDED'", institute.getId())).isEqualTo(1);
		addSlot(id, DAY, "16:00", "18:00", hall).andExpect(jsonPath("$.code").value("CLASS_CLOSED"));
	}

	@Test
	void aClassNeedsAnActiveTeacherAndAValidFee() throws Exception {
		long officer = newUser(institute, Role.OFFICE, "someone@example.com").getId();
		send("/classes", classBody(0, "Maths", officer, "2000", 30, TODAY, "ACTIVE")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("TEACHER_NOT_FOUND"));
		for (String fee : List.of("-1", "10.005")) {
			send("/classes", classBody(0, "Maths", teacher, fee, 30, TODAY, "ACTIVE")).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.fields[0].field").value("monthlyFee"));
		}
	}

	@Test
	void anotherInstituteSeesAndChangesNothing() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		long slot = read(addSlot(id, DAY, "16:00", "18:00", hall), "$.slots[0].id");
		long firstHall = hall;
		long firstTeacher = teacher;
		Institute first = institute;
		String firstOffice = office;
		int dates = dates(id).size();

		use(newInstitute());
		mvc.perform(as(office, get("/api/v1/classes"))).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(as(office, get("/api/v1/halls"))).andExpect(jsonPath("$.totalItems").value(1));
		mvc.perform(as(office, get("/api/v1/classes/" + id))).andExpect(status().isNotFound());
		mvc.perform(as(office, get("/api/v1/classes/" + id + "/sessions"))).andExpect(status().isNotFound());
		update(id, classBody(0, "X", teacher, "1", 30, TODAY, "INACTIVE")).andExpect(status().isNotFound());
		mvc.perform(json(as(office, patch("/api/v1/halls/" + firstHall)), "{\"name\": \"X\", \"capacity\": 1}"))
				.andExpect(status().isNotFound());
		addSlot(id, DAY, "10:00", "11:00", hall).andExpect(status().isNotFound());
		send("/classes", classBody(0, "X", firstTeacher, "1", 30, TODAY, "ACTIVE")).andExpect(status().isNotFound());
		// The same time in another institute's hall is no clash, but that hall cannot be used.
		long own = newClass("Maths 10", teacher, 30);
		addSlot(own, DAY, "16:00", "18:00", firstHall).andExpect(status().isNotFound());
		addSlot(own, DAY, "16:00", "18:00", hall).andExpect(status().isCreated());
		mvc.perform(as(office, delete("/api/v1/classes/" + own + "/slots/" + slot).param("from", TODAY.toString())))
				.andExpect(status().isNotFound());
		mvc.perform(as(office, delete("/api/v1/classes/" + id + "/slots/" + slot).param("from", TODAY.toString())))
				.andExpect(status().isNotFound());
		for (long classId : new long[] { id, own }) {
			mvc.perform(json(as(office, put("/api/v1/classes/" + classId + "/slots/" + slot)),
					slot(DAY, "08:00", "10:00", hall, TODAY))).andExpect(status().isNotFound());
		}

		timetable.createMissingSessions();
		assertThat(count("class_session s join class c on c.id = s.class_id where c.institute_id <> s.institute_id")).isZero();
		assertThat(dates(id)).hasSize(dates);
		mvc.perform(as(firstOffice, get("/api/v1/classes/" + id))).andExpect(jsonPath("$.name").value("Maths 10"));
		assertThat(first.getId()).isNotEqualTo(institute.getId());
	}

	@Test
	void onlyOwnersAndOfficeStaffHaveAccess() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		mvc.perform(as(tokenFor(institute, Role.OWNER), get("/api/v1/classes/" + id))).andExpect(status().isOk());
		for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
			office = tokenFor(institute, role);
			// Teachers may see the halls, because they can move their own classes.
			mvc.perform(as(office, get("/api/v1/halls")))
					.andExpect(role == Role.TEACHER ? status().isOk() : status().isForbidden());
			for (String path : List.of("/classes", "/classes/" + id, "/classes/" + id + "/sessions",
					"/classes/" + id + "/enrolments")) {
				mvc.perform(as(office, get("/api/v1" + path))).andExpect(status().isForbidden());
			}
			send("/halls", "{\"name\": \"X\", \"capacity\": 1}").andExpect(status().isForbidden());
			send("/classes", classBody(0, "X", teacher, "1", 30, TODAY, "ACTIVE")).andExpect(status().isForbidden());
			update(id, classBody(0, "X", teacher, "1", 30, TODAY, "ACTIVE")).andExpect(status().isForbidden());
			addSlot(id, DAY, "16:00", "18:00", hall).andExpect(status().isForbidden());
			enrol(id, 1, false).andExpect(status().isForbidden());
			send("/classes/" + id + "/enrolments/1/end", "{\"endDate\": \"%s\"}".formatted(TODAY))
					.andExpect(status().isForbidden());
			mvc.perform(json(as(office, patch("/api/v1/halls/" + hall)), "{\"version\": 0, \"name\": \"X\", \"capacity\": 1}"))
					.andExpect(status().isForbidden());
			mvc.perform(json(as(office, put("/api/v1/classes/" + id + "/slots/1")), slot(DAY, "08:00", "10:00", hall, TODAY)))
					.andExpect(status().isForbidden());
			mvc.perform(as(office, delete("/api/v1/classes/" + id + "/slots/1").param("from", TODAY.toString())))
					.andExpect(status().isForbidden());
		}
	}

	@Test
	void listsShowTimesAndSeatsAndCanBeFiltered() throws Exception {
		long id = newClass("Maths 10", teacher, 30);
		addSlot(id, DAY, "16:00", "18:00", hall);
		newClass("Science 10", teacher, 30);
		mvc.perform(as(office, get("/api/v1/classes").param("search", "maths 10").param("grade", "10")
				.param("status", "ACTIVE"))).andExpect(jsonPath("$.totalItems").value(1))
				.andExpect(jsonPath("$.items[0].slots.length()").value(1));
		mvc.perform(as(office, get("/api/v1/classes").param("grade", "11"))).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(as(office, get("/api/v1/classes"))).andExpect(jsonPath("$.items[1].name").value("Science 10"));
	}

	private ResultActions update(long id, String body) throws Exception {
		return mvc.perform(json(as(office, patch("/api/v1/classes/" + id)), body));
	}

	private List<LocalDate> dates(long classId) {
		return jdbc.queryForList("select cast(planned_date as char) from class_session where class_id = ? "
				+ "order by planned_date", String.class, classId).stream().map(LocalDate::parse).toList();
	}
}
