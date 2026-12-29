package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.service.onlinetest.TestMarkingService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Writing, taking and marking online tests (TST-1 to TST-8). */
class OnlineTestTests extends ClassTestBase {

	/** Worth 2 and 3 marks. The correct answers are B and A. The page also sends fields it was given, such as the ID. */
	private static final String QUESTIONS = """
			[{"id": 1, "text": "2 + 2?", "options": ["3", "4", "5"], "correctOption": 1, "marks": 2, "explanation": "SECRET"},
			 {"text": "3 x 3?", "options": ["9", "6"], "correctOption": 0, "marks": 3, "explanation": null}]""";

	@Autowired
	private InstituteSettingRepository settings;
	@Autowired
	private TestMarkingService marking;

	private String teacherToken;
	private long maths;
	private long amara;
	private long bimal;
	private String amaraToken;
	private long test;

	@Override
	void use(Institute chosen) throws Exception {
		super.use(chosen);
		TenantContext.runAs(chosen.getId(), () -> settings.save(new InstituteSetting()));
		teacherToken = tokenOf(chosen, teacher);
		maths = newClass("Maths 10", teacher, 30);
	}

	@BeforeEach
	void createTest() throws Exception {
		amara = newStudent("Amara");
		bimal = newStudent("Bimal");
		enrol(maths, amara, false).andExpect(status().isCreated());
		enrol(maths, bimal, false).andExpect(status().isCreated());
		amaraToken = studentToken(amara);
		test = newTest(-10, 60, 30, QUESTIONS);
	}

	@Test
	void aDraftIsCheckedAndHiddenFromStudents() throws Exception {
		save(0, -10, -20, QUESTIONS).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TEST_TIMES"));
		save(0, -10, 60, QUESTIONS.replace("\"correctOption\": 0", "\"correctOption\": 2"))
				.andExpect(jsonPath("$.code").value("CORRECT_ANSWER_MISSING"));
		save(0, -10, 60, QUESTIONS.replace("[\"9\", \"6\"]", "[\"9\"]")).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		save(0, -10, 60, "[]").andExpect(status().isOk()).andExpect(jsonPath("$.test.version").value(1));
		save(0, -10, 60, QUESTIONS).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
		change("open", 1).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("QUESTIONS_MISSING"));
		save(1, -10, 60, QUESTIONS).andExpect(jsonPath("$.test.totalMarks").value(5))
				.andExpect(jsonPath("$.questions[*].text", contains("2 + 2?", "3 x 3?")));

		mine(amaraToken).andExpect(jsonPath("$.items.length()").value(0));
		start(amaraToken).andExpect(status().isNotFound());
		change("open", 2).andExpect(status().isOk()).andExpect(jsonPath("$.test.state").value("OPEN"));
		save(3, -10, 60, "[]").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("QUESTIONS_MISSING"));
		save(3, -20, -10, QUESTIONS).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_CLOSED"));
		save(3, -10, 90, QUESTIONS.replace("2 + 2?", "2 + 3?")).andExpect(status().isOk())
				.andExpect(jsonPath("$.test.state").value("OPEN")).andExpect(jsonPath("$.questions[0].text").value("2 + 3?"));
		change("take-back", 4).andExpect(jsonPath("$.test.state").value("DRAFT"));
		mine(amaraToken).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	void aStudentTakesATestOnceWithoutSeeingTheAnswers() throws Exception {
		change("open", 0).andExpect(status().isOk());
		mine(amaraToken).andExpect(jsonPath("$.items[0].state").value("OPEN")).andExpect(content().string(not(containsString("2 + 2"))));
		long[] questions = questionIds();
		start(amaraToken).andExpect(status().isOk()).andExpect(jsonPath("$.questions.length()").value(2))
				.andExpect(content().string(not(containsString("correct")))).andExpect(content().string(not(containsString("SECRET"))));
		answer(amaraToken, questions[0], 0).andExpect(status().isNoContent());
		answer(amaraToken, questions[0], 1).andExpect(status().isNoContent());
		answer(amaraToken, questions[1], 2).andExpect(status().isBadRequest());
		answer(studentToken(bimal), questions[0], 1).andExpect(status().isNotFound());

		// The page was closed and opened again.
		start(amaraToken).andExpect(jsonPath("$.questions[0].choice").value(1)).andExpect(jsonPath("$.questions[1].choice").isEmpty());
		change("take-back", 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_STARTED"));
		save(1, -10, 60, QUESTIONS).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_STARTED"));
		mvc.perform(as(teacherToken, delete("/api/v1/tests/" + test))).andExpect(status().isConflict());

		submit(amaraToken).andExpect(status().isNoContent());
		submit(amaraToken).andExpect(status().isNoContent());
		answer(amaraToken, questions[1], 0).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_OVER"));
		start(amaraToken).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_OVER"));
		mine(amaraToken).andExpect(jsonPath("$.items[0].state").value("DONE")).andExpect(jsonPath("$.items[0].answersVisible").value(false));
		review(amaraToken).andExpect(status().isNotFound());
	}

	@Test
	void theTimeLimitIsKeptByTheServer() throws Exception {
		change("open", 0).andExpect(status().isOk());
		long[] questions = questionIds();
		start(amaraToken).andExpect(status().isOk());
		jdbc.update("update test_attempt set started_at = date_sub(started_at, interval 31 minute) where test_id = ?", test);
		answer(amaraToken, questions[0], 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_OVER"));
		start(amaraToken).andExpect(status().isConflict());

		long later = newTest(30, 60, 30, QUESTIONS);
		test = later;
		change("open", 0).andExpect(jsonPath("$.test.state").value("SCHEDULED"));
		start(amaraToken).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_NOT_OPEN"));
		test = newTest(-10, 20, 30, QUESTIONS);
		change("open", 0).andExpect(status().isOk());
		// Less time is left than the limit.
		assertThat(read(start(amaraToken), "$.secondsLeft")).isBetween(1100L, 1200L);
		mvc.perform(json(as(teacherToken, post("/api/v1/tests/" + test + "/closing")),
				"{\"version\": 1, \"closesAt\": \"%s\"}".formatted(inMinutes(90)))).andExpect(status().isOk());
		assertThat(read(start(amaraToken), "$.secondsLeft")).isBetween(1700L, 1800L);
	}

	@Test
	void aClosedTestIsMarkedAndPublishedLikeAnExam() throws Exception {
		change("open", 0).andExpect(status().isOk());
		long[] questions = questionIds();
		start(amaraToken).andExpect(status().isOk());
		answer(amaraToken, questions[0], 1);
		answer(amaraToken, questions[1], 1);
		marking.markClosed();
		assertThat(count("exam where institute_id = ?", institute.getId())).isZero();

		// Amara never pressed submit, and Bimal never came.
		close();
		start(studentToken(bimal)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_CLOSED"));
		marking.markClosed();
		marking.markClosed();
		assertThat(count("exam where institute_id = ?", institute.getId())).isEqualTo(1);
		long exam = read(mvc.perform(as(teacherToken, get("/api/v1/tests/" + test))).andExpect(jsonPath("$.test.state").value("MARKED")),
				"$.test.examId");
		mvc.perform(as(teacherToken, get("/api/v1/exams/" + exam))).andExpect(jsonPath("$.exam.totalMarks").value(5))
				.andExpect(jsonPath("$.exam.status").value("DRAFT")).andExpect(jsonPath("$.students[0].marks").value(2.0))
				.andExpect(jsonPath("$.students[1].absent").value(true));
		mvc.perform(as(teacherToken, delete("/api/v1/exams/" + exam))).andExpect(jsonPath("$.code").value("EXAM_FROM_TEST"));
		mvc.perform(as(amaraToken, get("/api/v1/me/results"))).andExpect(jsonPath("$.items.length()").value(0));
		review(amaraToken).andExpect(status().isNotFound());

		mvc.perform(json(as(teacherToken, post("/api/v1/exams/" + exam + "/publish")), "{\"version\": 0}")).andExpect(status().isOk());
		mvc.perform(as(amaraToken, get("/api/v1/me/results"))).andExpect(jsonPath("$.items[0].marks").value(2.0));
		mine(amaraToken).andExpect(jsonPath("$.items[0].answersVisible").value(true));
		review(amaraToken).andExpect(jsonPath("$.questions[0].explanation").value("SECRET"))
				.andExpect(jsonPath("$.questions[1].choice").value(1)).andExpect(jsonPath("$.questions[1].correctOption").value(0));
		mine(studentToken(bimal)).andExpect(jsonPath("$.items[0].state").value("MISSED"));
		String newcomer = studentToken(newStudent("New"));
		review(newcomer).andExpect(status().isNotFound());
		mine(newcomer).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	void twoClicksStartOneAttempt() throws Exception {
		change("open", 0).andExpect(status().isOk());
		List<Integer> answers = IntStream.range(0, 4).parallel().mapToObj(i -> {
			try {
				return start(amaraToken).andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(answers).containsOnly(200);
		assertThat(count("test_attempt where test_id = ?", test)).isEqualTo(1);
	}

	@Test
	void eachRoleSeesOnlyItsOwnPart() throws Exception {
		change("open", 0).andExpect(status().isOk());
		for (String token : new String[] { office, tokenFor(institute, Role.OWNER) }) {
			mvc.perform(as(token, get("/api/v1/tests/" + test))).andExpect(status().isOk());
			mvc.perform(as(token, get("/api/v1/classes/" + maths + "/tests"))).andExpect(jsonPath("$.items.length()").value(1));
			refuseChanges(token, 403);
			refuseStudentRequests(token);
		}
		for (String token : new String[] { amaraToken, tokenFor(institute, Role.PARENT) }) {
			mvc.perform(as(token, get("/api/v1/tests/" + test))).andExpect(status().isForbidden());
			mvc.perform(as(token, get("/api/v1/classes/" + maths + "/tests"))).andExpect(status().isForbidden());
			refuseChanges(token, 403);
		}
		String otherTeacher = tokenFor(institute, Role.TEACHER);
		mvc.perform(as(otherTeacher, get("/api/v1/tests/" + test))).andExpect(status().isNotFound());
		refuseChanges(otherTeacher, 404);
		refuseStudentRequests(teacherToken);
		refuseStudentRequests(tokenFor(institute, Role.PARENT));
		// A student of the institute who is not in this class.
		start(studentToken(newStudent("Outsider"))).andExpect(status().isNotFound());
	}

	@Test
	void anotherInstituteCannotReachTests() throws Exception {
		change("open", 0).andExpect(status().isOk());
		long[] questions = questionIds();
		start(amaraToken).andExpect(status().isOk());
		Institute first = institute;
		long firstClass = maths;
		use(newInstitute());
		long theirs = maths;
		long stranger = newStudent("Stranger");
		enrol(theirs, stranger, false).andExpect(status().isCreated());
		String token = studentToken(stranger);
		mine(token).andExpect(jsonPath("$.items.length()").value(0));
		start(token).andExpect(status().isNotFound());
		answer(token, questions[0], 1).andExpect(status().isNotFound());
		submit(token).andExpect(status().isNotFound());
		review(token).andExpect(status().isNotFound());
		mvc.perform(as(tokenFor(institute, Role.OWNER), get("/api/v1/tests/" + test))).andExpect(status().isNotFound());
		maths = firstClass;
		mvc.perform(as(teacherToken, get("/api/v1/classes/" + firstClass + "/tests"))).andExpect(status().isNotFound());
		refuseChanges(teacherToken, 404);

		close();
		marking.markClosed();
		assertThat(count("exam where institute_id = ?", first.getId())).isEqualTo(1);
		assertThat(count("exam_mark where institute_id = ?", first.getId())).isEqualTo(2);
		assertThat(count("exam where institute_id = ?", institute.getId())).isZero();
	}

	@Test
	void theExamOfATestFollowsTheTest() throws Exception {
		change("open", 0).andExpect(status().isOk());
		start(amaraToken).andExpect(status().isOk());
		close();
		marking.markClosed();
		long exam = examOf(test);
		String date = jdbc.queryForObject("select exam_date from exam where id = ?", String.class, exam);
		String values = "{\"version\": 0, \"title\": \"%s\", \"examDate\": \"%s\", \"totalMarks\": %d}";
		mvc.perform(json(as(teacherToken, patch("/api/v1/exams/" + exam)), values.formatted("Quiz", date, 100)))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EXAM_FROM_TEST"));
		mvc.perform(json(as(teacherToken, patch("/api/v1/exams/" + exam)), values.formatted("Quiz", "2026-01-01", 5)))
				.andExpect(jsonPath("$.code").value("EXAM_FROM_TEST"));
		mvc.perform(json(as(teacherToken, patch("/api/v1/exams/" + exam)), values.formatted("Quiz 1", date, 5)))
				.andExpect(status().isOk());
		mvc.perform(as(teacherToken, delete("/api/v1/tests/" + test))).andExpect(jsonPath("$.code").value("TEST_STARTED"));
	}

	@Test
	void aTestNobodyTookIsTakenBackOrDeletedWithItsMarks() throws Exception {
		change("open", 0).andExpect(status().isOk());
		close();
		change("take-back", 1).andExpect(jsonPath("$.test.state").value("DRAFT"));
		marking.markClosed();
		assertThat(count("exam where institute_id = ?", institute.getId())).isZero();

		test = newTest(-10, 60, 30, QUESTIONS);
		change("open", 0).andExpect(status().isOk());
		close();
		marking.markClosed();
		assertThat(count("exam_mark where institute_id = ?", institute.getId())).isEqualTo(2);
		mvc.perform(as(teacherToken, delete("/api/v1/tests/" + test))).andExpect(status().isNoContent());
		assertThat(count("exam where institute_id = ?", institute.getId())).isZero();

		test = newTest(-10, 60, 30, QUESTIONS);
		change("open", 0).andExpect(status().isOk());
		close();
		marking.markClosed();
		mvc.perform(json(as(teacherToken, post("/api/v1/exams/" + examOf(test) + "/publish")), "{\"version\": 0}"))
				.andExpect(status().isOk());
		mvc.perform(as(teacherToken, delete("/api/v1/tests/" + test))).andExpect(jsonPath("$.code").value("EXAM_PUBLISHED"));
		assertThat(count("online_test where id = ?", test)).isEqualTo(1);
	}

	/** Every request of a student, for someone who may not make it. */
	private void refuseStudentRequests(String token) throws Exception {
		mine(token).andExpect(status().isForbidden());
		start(token).andExpect(status().isForbidden());
		answer(token, 1, 0).andExpect(status().isForbidden());
		submit(token).andExpect(status().isForbidden());
		review(token).andExpect(status().isForbidden());
	}

	private void refuseChanges(String token, int expected) throws Exception {
		mvc.perform(json(as(token, post("/api/v1/classes/" + maths + "/tests")), body(0, -10, 60, 30, "[]")))
				.andExpect(status().is(expected));
		mvc.perform(json(as(token, put("/api/v1/tests/" + test)), body(1, -10, 60, 30, "[]"))).andExpect(status().is(expected));
		for (String action : new String[] { "open", "take-back" }) {
			mvc.perform(json(as(token, post("/api/v1/tests/" + test + "/" + action)), "{\"version\": 1}")).andExpect(status().is(expected));
		}
		mvc.perform(json(as(token, post("/api/v1/tests/" + test + "/closing")),
				"{\"version\": 1, \"closesAt\": \"%s\"}".formatted(inMinutes(90)))).andExpect(status().is(expected));
		mvc.perform(as(token, delete("/api/v1/tests/" + test))).andExpect(status().is(expected));
	}

	/** Moves the test into the past, as if two hours had gone by. */
	private void close() {
		jdbc.update("update online_test set opens_at = date_sub(opens_at, interval 2 hour), "
				+ "closes_at = date_sub(closes_at, interval 2 hour) where id = ?", test);
		// Just after midnight, two hours ago was yesterday.
		jdbc.update("update enrolment set start_date = date_sub(start_date, interval 1 day) where class_id = ?", maths);
	}

	private long examOf(long testId) {
		return jdbc.queryForObject("select exam_id from online_test where id = ?", Long.class, testId);
	}

	private long[] questionIds() {
		return jdbc.queryForList("select id from test_question where test_id = ? order by position", Long.class, test).stream()
				.mapToLong(Long::longValue).toArray();
	}

	private String studentToken(long studentId) {
		return tokenOf(institute, jdbc.queryForObject("select user_id from student where id = ?", Long.class, studentId));
	}

	private long newTest(int opens, int closes, int minutes, String questions) throws Exception {
		return read(mvc.perform(json(as(teacherToken, post("/api/v1/classes/" + maths + "/tests")),
				body(0, opens, closes, minutes, questions))).andExpect(status().isCreated()), "$.test.id");
	}

	private ResultActions save(int version, int opens, int closes, String questions) throws Exception {
		return mvc.perform(json(as(teacherToken, put("/api/v1/tests/" + test)), body(version, opens, closes, 30, questions)));
	}

	private ResultActions change(String action, int version) throws Exception {
		return mvc.perform(json(as(teacherToken, post("/api/v1/tests/" + test + "/" + action)), "{\"version\": %d}".formatted(version)));
	}

	private ResultActions mine(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/me/tests")));
	}

	private ResultActions start(String token) throws Exception {
		return mvc.perform(as(token, post("/api/v1/me/tests/" + test + "/start")));
	}

	private ResultActions answer(String token, long question, int choice) throws Exception {
		return mvc.perform(json(as(token, put("/api/v1/me/tests/" + test + "/answers/" + question)), "{\"choice\": %d}".formatted(choice)));
	}

	private ResultActions submit(String token) throws Exception {
		return mvc.perform(as(token, post("/api/v1/me/tests/" + test + "/submit")));
	}

	private ResultActions review(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/me/tests/" + test + "/review")));
	}

	private static String inMinutes(int minutes) {
		return Instant.now().plus(Duration.ofMinutes(minutes)).toString();
	}

	private static String body(int version, int opens, int closes, int minutes, String questions) {
		return """
				{"id": 1, "state": "DRAFT", "version": %d, "title": "Quiz", "opensAt": "%s", "closesAt": "%s", "minutes": %d, "questions": %s}"""
				.formatted(version, inMinutes(opens), inMinutes(closes), minutes, questions);
	}
}
