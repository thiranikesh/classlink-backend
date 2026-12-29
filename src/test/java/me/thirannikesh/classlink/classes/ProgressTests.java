package me.thirannikesh.classlink.classes;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;

/** The progress of a class and of one student, for the teacher. */
class ProgressTests extends ClassTestBase {

	private String teacherToken;
	private long maths;

	@Override
	void use(Institute chosen) throws Exception {
		super.use(chosen);
		teacherToken = tokenOf(chosen, teacher);
		maths = newClass("Maths 10", teacher, 30);
	}

	@Test
	void studentsWhoNeedHelpComeFirstWithTheReason() throws Exception {
		long asha = enrolled("Asha");
		long bimal = enrolled("Bimal");
		long chathura = enrolled("Chathura");
		long dilini = enrolled("Dilini");
		enrolled("Eranga");
		long first = exam(maths, "First", 30, 50, "PUBLISHED");
		long second = exam(maths, "Second", 20, 100, "PUBLISHED");
		long third = exam(maths, "Third", 10, 100, "PUBLISHED");
		// Asha stays at 40, which is not below 40, and falls by 14.9.
		mark(first, asha, "22.5");
		mark(second, asha, "45");
		mark(third, asha, "30.1");
		// Bimal falls by exactly 15.
		mark(first, bimal, "40");
		mark(second, bimal, "80");
		mark(third, bimal, "65");
		// Chathura missed two of three. Dilini is low.
		mark(first, chathura, null);
		mark(second, chathura, "90");
		mark(third, chathura, null);
		mark(first, dilini, "19.9");

		ofClass(teacherToken, maths).andExpect(status().isOk())
				.andExpect(jsonPath("$.students[*].fullName", contains("Bimal", "Chathura", "Dilini", "Asha", "Eranga")))
				.andExpect(jsonPath("$.students[0].reasons", contains("FALLING")))
				.andExpect(jsonPath("$.students[0].change").value(-15.0))
				.andExpect(jsonPath("$.students[1].reasons", contains("MISSED_EXAMS")))
				.andExpect(jsonPath("$.students[2].reasons", contains("LOW_AVERAGE")))
				.andExpect(jsonPath("$.students[2].average").value(39.8))
				.andExpect(jsonPath("$.students[2].change").isEmpty())
				.andExpect(jsonPath("$.students[3].reasons", empty())).andExpect(jsonPath("$.students[3].average").value(40.0))
				.andExpect(jsonPath("$.students[4].average").isEmpty())
				.andExpect(jsonPath("$.needHelp").value(3))
				// 8 of 10 marks are not absences.
				.andExpect(jsonPath("$.participation").value(80.0))
				.andExpect(jsonPath("$.exams[*].title", contains("First", "Second", "Third")))
				.andExpect(jsonPath("$.exams[1].average").value(71.7)).andExpect(jsonPath("$.average").value(58.1));
	}

	@Test
	void draftsOtherClassesAndOldAbsencesDoNotCount() throws Exception {
		long asha = enrolled("Asha");
		long other = newClass("Secret science", newTeacher(), 30);
		enrol(other, asha, false).andExpect(status().isCreated());
		long hidden = exam(other, "Hidden exam", 5, 100, "PUBLISHED");
		mark(hidden, asha, "3");
		insert("test_attempt", "test_id, student_id, started_at", "?, ?, utc_timestamp()", quiz(other, hidden), asha);
		insert("student_question", "class_id, student_id, question, kind", "?, ?, 'Hidden?', 'OFF_TOPIC'", other, asha);
		mark(exam(maths, "Draft", 1, 100, "DRAFT"), asha, "1");
		mark(exam(maths, "A", 40, 100, "PUBLISHED"), asha, null);
		mark(exam(maths, "B", 30, 100, "PUBLISHED"), asha, null);
		mark(exam(maths, "C", 20, 100, "PUBLISHED"), asha, "60");
		mark(exam(maths, "D", 10, 100, "PUBLISHED"), asha, "70");
		ofClass(teacherToken, maths).andExpect(jsonPath("$.students[0].average").value(65.0))
				.andExpect(jsonPath("$.students[0].missed").value(2)).andExpect(jsonPath("$.needHelp").value(0))
				.andExpect(jsonPath("$.exams.length()").value(4));
		mvc.perform(as(teacherToken, get("/api/v1/classes/" + maths + "/questions?studentId=" + asha)))
				.andExpect(jsonPath("$.items", empty()));
		ofStudent(teacherToken, maths, asha).andExpect(jsonPath("$.progress.average").value(65.0))
				.andExpect(jsonPath("$.tests", empty())).andExpect(jsonPath("$.questionsAsked").value(0))
				.andExpect(content().string(not(containsString("Hidden")))).andExpect(content().string(not(containsString("Secret"))));
	}

	@Test
	void aNewClassHasNothingToShowYet() throws Exception {
		ofClass(teacherToken, maths).andExpect(status().isOk()).andExpect(jsonPath("$.students", empty()))
				.andExpect(jsonPath("$.average").isEmpty()).andExpect(jsonPath("$.participation").isEmpty());
		// Everyone was absent.
		mark(exam(maths, "Empty", 1, 100, "PUBLISHED"), enrolled("Asha"), null);
		ofClass(teacherToken, maths).andExpect(jsonPath("$.exams[0].average").isEmpty())
				.andExpect(jsonPath("$.average").isEmpty()).andExpect(jsonPath("$.participation").value(0.0));
	}

	@Test
	void theQuestionsAStudentGotWrongAreShownAfterPublishing() throws Exception {
		long asha = enrolled("Asha");
		long exam = exam(maths, "Quiz", 1, 3, "DRAFT");
		mark(exam, asha, "1");
		long test = quiz(maths, exam);
		long right = question(test, 0, "Right one");
		long wrong = question(test, 1, "Wrong one");
		question(test, 2, "Skipped one");
		long attempt = insert("test_attempt", "test_id, student_id, started_at", "?, ?, utc_timestamp()", test, asha);
		insert("test_answer", "attempt_id, question_id, choice", "?, ?, 1", attempt, right);
		insert("test_answer", "attempt_id, question_id, choice", "?, ?, 0", attempt, wrong);

		ofStudent(teacherToken, maths, asha).andExpect(jsonPath("$.tests", empty()));
		jdbc.update("update exam set status = 'PUBLISHED' where id = ?", exam);
		ofStudent(teacherToken, maths, asha).andExpect(jsonPath("$.tests[0].questionCount").value(3))
				.andExpect(jsonPath("$.tests[0].wrong[*].text", contains("Wrong one", "Skipped one")))
				.andExpect(jsonPath("$.tests[0].wrong[0].choice").value(0))
				.andExpect(jsonPath("$.tests[0].wrong[1].choice").isEmpty());
	}

	@Test
	void theQuestionsToTheAiCanBeReadForOneStudent() throws Exception {
		long asha = enrolled("Asha");
		long bimal = enrolled("Bimal");
		for (long student : new long[] { asha, bimal }) {
			insert("student_question", "class_id, student_id, question, kind", "?, ?, 'Why?', 'OFF_TOPIC'", maths, student);
		}
		ofStudent(teacherToken, maths, asha).andExpect(jsonPath("$.questionsAsked").value(1));
		mvc.perform(as(teacherToken, get("/api/v1/classes/" + maths + "/questions?studentId=" + asha)))
				.andExpect(jsonPath("$.items[*].studentName", contains("Asha")));
	}

	@Test
	void onlyTheTeacherOfTheClassSeesProgress() throws Exception {
		long asha = enrolled("Asha");
		for (Role role : new Role[] { Role.OWNER, Role.OFFICE, Role.STUDENT, Role.PARENT }) {
			ofClass(tokenFor(institute, role), maths).andExpect(status().isForbidden());
			ofStudent(tokenFor(institute, role), maths, asha).andExpect(status().isForbidden());
		}
		String otherTeacher = tokenFor(institute, Role.TEACHER);
		ofClass(otherTeacher, maths).andExpect(status().isNotFound());
		ofStudent(otherTeacher, maths, asha).andExpect(status().isNotFound());
		// A student of the institute who was never in the class.
		ofStudent(teacherToken, maths, newStudent("Outsider")).andExpect(status().isNotFound());

		// Someone who starts later is not in the class yet.
		jdbc.update("update enrolment set start_date = date_add(start_date, interval 9 day) where student_id = ?", asha);
		ofStudent(teacherToken, maths, asha).andExpect(status().isNotFound());
		jdbc.update("update enrolment set start_date = date_sub(start_date, interval 9 day) where student_id = ?", asha);

		// Someone who left is no longer in the list, but their page still opens.
		jdbc.update("update enrolment set start_date = date_sub(start_date, interval 9 day), end_date = start_date where student_id = ?", asha);
		jdbc.update("update enrolment set end_date = date_add(start_date, interval 5 day) where student_id = ?", asha);
		ofClass(teacherToken, maths).andExpect(jsonPath("$.students", empty()));
		ofStudent(teacherToken, maths, asha).andExpect(status().isOk());

		long firstClass = maths;
		use(newInstitute());
		ofClass(teacherToken, firstClass).andExpect(status().isNotFound());
		ofStudent(teacherToken, firstClass, asha).andExpect(status().isNotFound());
		ofStudent(teacherToken, maths, asha).andExpect(status().isNotFound());
	}

	private long enrolled(String name) throws Exception {
		long student = newStudent(name);
		enrol(maths, student, false).andExpect(status().isCreated());
		return student;
	}

	private long exam(long classId, String title, int daysAgo, int total, String status) {
		return insert("exam", "class_id, title, exam_date, total_marks, status, updated_at", "?, ?, ?, ?, ?, utc_timestamp()",
				classId, title, LocalDate.now().minusDays(daysAgo).toString(), total, status);
	}

	/** Null marks mean absent. */
	private void mark(long exam, long student, String marks) {
		insert("exam_mark", "exam_id, student_id, marks, absent, updated_at", "?, ?, ?, ?, utc_timestamp()", exam, student, marks,
				marks == null);
	}

	private long quiz(long classId, long exam) {
		return insert("online_test", "class_id, title, opens_at, closes_at, minutes, status, exam_id, updated_at",
				"?, 'Quiz', date_sub(utc_timestamp(), interval 1 hour), utc_timestamp(), 10, 'OPENED', ?, utc_timestamp()", classId, exam);
	}

	private long question(long test, int position, String text) {
		return insert("test_question", "test_id, position, text, options, correct_option, marks", "?, ?, ?, '[\"a\", \"b\"]', 1, 1",
				test, position, text);
	}

	private long insert(String table, String columns, String places, Object... values) {
		jdbc.update("insert into " + table + " (institute_id, created_at, " + columns + ") values (" + institute.getId()
				+ ", utc_timestamp(), " + places + ")", values);
		return jdbc.queryForObject("select max(id) from " + table + " where institute_id = ?", Long.class, institute.getId());
	}

	private ResultActions ofClass(String token, long classId) throws Exception {
		return mvc.perform(as(token, get("/api/v1/classes/" + classId + "/progress")));
	}

	private ResultActions ofStudent(String token, long classId, long studentId) throws Exception {
		return mvc.perform(as(token, get("/api/v1/classes/" + classId + "/students/" + studentId + "/progress")));
	}
}
