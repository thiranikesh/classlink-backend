package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.classes.Medium;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteSetting;
import me.thirannikesh.classlink.exception.AnswerTooLongException;
import me.thirannikesh.classlink.exception.ExternalServiceException;
import me.thirannikesh.classlink.integration.ai.AiProvider;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Students ask the AI about the subject of a class. The AI itself is replaced. */
class StudentQuestionTests extends ClassTestBase {

	@Autowired
	private InstituteSettingRepository settings;

	private String teacherToken;
	private String amara;
	private long maths;

	@Override
	void use(Institute chosen) throws Exception {
		super.use(chosen);
		TenantContext.runAs(chosen.getId(), () -> settings.save(new InstituteSetting()));
		jdbc.update("update institute set ai_limit = 50 where id = ?", chosen.getId());
		setting("student_ai_enabled = true");
		teacherToken = tokenOf(chosen, teacher);
		maths = newClass("Secret class name", teacher, 30);
		long student = newStudent("K.Amara Kumari De Zoysa");
		enrol(maths, student, false).andExpect(status().isCreated());
		amara = studentToken(student);
	}

	@BeforeEach
	void answerEverything() {
		reply("subject", "Because", true);
	}

	@Test
	void anAnswerIsSavedAndShownToTheStudentAndTheTeacher() throws Exception {
		ask(amara, "Why?").andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("ANSWERED"))
				.andExpect(jsonPath("$.answer").value("Because"));
		reply("subject", "Perhaps", false);
		ask(amara, "How?").andExpect(jsonPath("$.kind").value("UNSURE"));
		own(amara).andExpect(jsonPath("$.items[*].question", contains("How?", "Why?")));
		mvc.perform(as(amara, get("/api/v1/me/questions/allowance"))).andExpect(jsonPath("$.enabled").value(true))
				.andExpect(jsonPath("$.left").value(3));
		ofClass(teacherToken).andExpect(jsonPath("$.items[0].studentName").value("K.Amara Kumari De Zoysa"));
	}

	@Test
	void otherSubjectsAndPersonalProblemsGetNoAiAnswer() throws Exception {
		reply("other", "Secret text", true);
		ask(amara, "Who won the match?").andExpect(jsonPath("$.kind").value("OFF_TOPIC")).andExpect(jsonPath("$.answer").isEmpty());
		reply("personal", "Secret text", true);
		long id = id(ask(amara, "I am scared").andExpect(jsonPath("$.kind").value("PERSONAL")).andExpect(jsonPath("$.answer").isEmpty()));
		report(amara, id).andExpect(status().isNotFound());
	}

	@Test
	void personalDetailsAreNotSentToTheAi() throws Exception {
		String number = jdbc.queryForObject("select student_no from student where institute_id = ?", String.class, institute.getId());
		ask(amara, "I am amara, no " + number + ", call 077 123 4567, 0771 234 567, 077 1234 567, +94-77-1234567 or a.b@mail.com. List 0 1 2 3 4 5 6 7 8 9. මම දන්නේ නැහැ. What is 1234567 + 0?")
				.andExpect(status().isCreated());
		ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
		verify(aiProvider).ask(eq(Medium.SINHALA), any(), sent.capture(), any(), anyInt());
		assertThat(sent.getValue()).isEqualTo("""
				Subject: Maths
				Grade: 10
				Question: I am [...], no [...], call [...], [...], [...], [...] or [...]. List 0 1 2 3 4 5 6 7 8 9. මම දන්නේ නැහැ. What is 1234567 + 0?""");
	}

	@Test
	void theDailyLimitHoldsAndFailuresAreNotCounted() throws Exception {
		setting("student_ai_daily_limit = 2");
		when(aiProvider.ask(any(), any(), any(), any(), anyInt())).thenThrow(new ExternalServiceException("AI_UNAVAILABLE", "No answer"));
		ask(amara, "Why?").andExpect(status().isServiceUnavailable());
		for (String unreadable : new String[] { "{", "null", "{\"kind\": \"subject\", \"answer\": \" \", \"sure\": true}" }) {
			raw(unreadable);
			ask(amara, "Why?").andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
		}
		assertThat(count("ai_usage where institute_id = ?", institute.getId())).isZero();

		long bimalId = newStudent("Bimal");
		enrol(maths, bimalId, false).andExpect(status().isCreated());
		String bimal = studentToken(bimalId);
		reply("subject", "Because", true);
		List<Integer> results = IntStream.range(0, 4).parallel().mapToObj(i -> {
			try {
				return ask(bimal, "Why?").andReturn().getResponse().getStatus();
			} catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		}).toList();
		assertThat(results).containsAnyOf(201).allMatch(result -> result == 201 || result == 429);
		assertThat(count("student_question where student_id = ?", bimalId)).isBetween(1, 2);
	}

	@Test
	void theLimitOfTheDayIsExplained() throws Exception {
		setting("student_ai_daily_limit = 1");
		ask(amara, "Why?").andExpect(status().isCreated());
		ask(amara, "Why?").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("AI_DAILY_LIMIT"));
		mvc.perform(as(amara, get("/api/v1/me/questions/allowance"))).andExpect(jsonPath("$.left").value(0));
		jdbc.update("update ai_usage set created_at = date_sub(created_at, interval 1 day) where institute_id = ?", institute.getId());
		ask(amara, "Why?").andExpect(status().isCreated());
	}

	@Test
	void anAnswerThatIsTooLongCountsBecauseItUsedTokens() throws Exception {
		setting("student_ai_daily_limit = 1");
		doThrow(new AnswerTooLongException(10, 2500)).when(aiProvider).ask(any(), any(), any(), any(), anyInt());
		ask(amara, "Write 5000 words").andExpect(jsonPath("$.code").value("AI_TOO_LONG"));
		ask(amara, "Write 5000 words").andExpect(jsonPath("$.code").value("AI_DAILY_LIMIT"));
		assertThat(count("ai_usage where tokens_out = 2500 and institute_id = ?", institute.getId())).isEqualTo(1);
	}

	@Test
	void theMonthlyLimitOfTheInstituteHolds() throws Exception {
		jdbc.update("update institute set ai_limit = 1 where id = ?", institute.getId());
		ask(amara, "Why?").andExpect(status().isCreated());
		ask(amara, "Why?").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("AI_LIMIT"));
	}

	@Test
	void onlyStudentsInTheClassTodayMayAsk() throws Exception {
		jdbc.update("update enrolment set end_date = start_date where institute_id = ?", institute.getId());
		ask(amara, "Why?").andExpect(status().isNotFound());
		jdbc.update("update enrolment set end_date = null, start_date = date_add(curdate(), interval 3 day) where institute_id = ?", institute.getId());
		ask(amara, "Why?").andExpect(status().isNotFound());
	}

	@Test
	void nothingIsAskedWhenTurnedOffOrDuringATest() throws Exception {
		setting("student_ai_enabled = false");
		ask(amara, "Why?").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AI_QUESTIONS_OFF"));
		mvc.perform(as(amara, get("/api/v1/me/questions/allowance"))).andExpect(jsonPath("$.enabled").value(false));
		setting("student_ai_enabled = true");

		// The same subject in another class of the student is closed too, but not a class of others.
		long revision = newClass("Revision", teacher, 30);
		long test = openTest(revision);
		ask(amara, "Why?").andExpect(status().isCreated());
		enrol(revision, jdbc.queryForObject("select id from student where institute_id = ?", Long.class, institute.getId()), false)
				.andExpect(status().isCreated());
		ask(amara, "Why?").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AI_TEST_OPEN"));
		jdbc.update("update class set subject = 'History' where id = ?", revision);
		ask(amara, "Why?").andExpect(status().isCreated());
		jdbc.update("update online_test set class_id = ? where id = ?", maths, test);
		ask(amara, "Why?").andExpect(jsonPath("$.code").value("AI_TEST_OPEN"));
		// Late answers are still accepted for a few seconds.
		jdbc.update("update online_test set closes_at = date_sub(utc_timestamp(), interval 2 second) where id = ?", test);
		ask(amara, "Why?").andExpect(jsonPath("$.code").value("AI_TEST_OPEN"));
		jdbc.update("update online_test set opens_at = date_sub(opens_at, interval 2 day), "
				+ "closes_at = date_sub(closes_at, interval 2 day) where id = ?", test);
		ask(amara, "Why?").andExpect(status().isCreated());
	}

	@Test
	void aReportedAnswerComesFirstAndIsCorrected() throws Exception {
		long first = id(ask(amara, "First?"));
		id(ask(amara, "Second?"));
		report(amara, first).andExpect(status().isOk()).andExpect(jsonPath("$.reported").value(true));
		long version = read(ofClass(teacherToken).andExpect(jsonPath("$.items[*].question", contains("First?", "Second?"))), "$.items[0].version");
		correct(teacherToken, first, version - 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECORD_CHANGED"));
		correct(teacherToken, first, version).andExpect(status().isOk());
		ofClass(teacherToken).andExpect(jsonPath("$.items[*].question", contains("Second?", "First?")));
		own(amara).andExpect(jsonPath("$.items[1].correction").value("In fact"));
	}

	@Test
	void theAiIsNotCalledInsideATransaction() throws Exception {
		when(aiProvider.ask(any(), any(), any(), any(), anyInt())).thenAnswer(call -> {
			assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
			return new AiProvider.Answer("{\"kind\": \"subject\", \"answer\": \"A\", \"sure\": true}", 1, 1);
		});
		ask(amara, "Why?").andExpect(status().isCreated());
	}

	@Test
	void eachRoleAndInstituteSeesOnlyItsOwnQuestions() throws Exception {
		long question = id(ask(amara, "Why?"));
		for (Role role : new Role[] { Role.OWNER, Role.OFFICE, Role.TEACHER, Role.PARENT }) {
			refuseStudentRequests(tokenFor(institute, role), question, 403);
		}
		for (String token : new String[] { amara, tokenFor(institute, Role.OWNER), tokenFor(institute, Role.OFFICE), tokenFor(institute, Role.PARENT) }) {
			ofClass(token).andExpect(status().isForbidden());
			correct(token, question, 0).andExpect(status().isForbidden());
		}
		String otherTeacher = tokenFor(institute, Role.TEACHER);
		ofClass(otherTeacher).andExpect(status().isNotFound());
		correct(otherTeacher, question, 0).andExpect(status().isNotFound());
		// Another student of the institute, who is not in the class.
		String outsider = studentToken(newStudent("Outsider"));
		ask(outsider, "Why?").andExpect(status().isNotFound());
		own(outsider).andExpect(jsonPath("$.items.length()").value(0));
		report(outsider, question).andExpect(status().isNotFound());

		long firstClass = maths;
		use(newInstitute());
		maths = firstClass;
		ask(amara, "Why?").andExpect(status().isNotFound());
		own(amara).andExpect(jsonPath("$.items.length()").value(0));
		report(amara, question).andExpect(status().isNotFound());
		ofClass(teacherToken).andExpect(status().isNotFound());
		correct(teacherToken, question, 0).andExpect(status().isNotFound());
		verify(aiProvider).ask(any(), any(), any(), any(), anyInt());
	}

	@Test
	void theQuestionIsChecked() throws Exception {
		ask(amara, " ").andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		ask(amara, "a".repeat(501)).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		verify(aiProvider, never()).ask(any(), any(), any(), any(), anyInt());
	}

	private void refuseStudentRequests(String token, long question, int expected) throws Exception {
		ask(token, "Why?").andExpect(status().is(expected));
		own(token).andExpect(status().is(expected));
		report(token, question).andExpect(status().is(expected));
		mvc.perform(as(token, get("/api/v1/me/questions/allowance"))).andExpect(status().is(expected));
	}

	private long openTest(long classId) throws Exception {
		long test = read(mvc.perform(json(as(teacherToken, post("/api/v1/classes/" + classId + "/tests")), """
				{"version": 0, "title": "Quiz", "opensAt": "%s", "closesAt": "%s", "minutes": 30, "questions":
				 [{"text": "Q", "options": ["1", "2"], "correctOption": 0, "marks": 1, "explanation": null}]}"""
				.formatted(Instant.now().minus(Duration.ofMinutes(5)), Instant.now().plus(Duration.ofDays(1)))))
				.andExpect(status().isCreated()), "$.test.id");
		mvc.perform(json(as(teacherToken, post("/api/v1/tests/" + test + "/open")), "{\"version\": 0}")).andExpect(status().isOk());
		return test;
	}

	private void setting(String change) {
		jdbc.update("update institute_setting set " + change + " where institute_id = ?", institute.getId());
	}

	private String studentToken(long studentId) {
		return tokenOf(institute, jdbc.queryForObject("select user_id from student where id = ?", Long.class, studentId));
	}

	private void reply(String kind, String answer, boolean sure) {
		raw("{\"kind\": \"%s\", \"answer\": \"%s\", \"sure\": %b}".formatted(kind, answer, sure));
	}

	private void raw(String json) {
		doReturn(new AiProvider.Answer(json, 10, 20)).when(aiProvider).ask(any(), any(), any(), any(), anyInt());
	}

	private ResultActions ask(String token, String question) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/me/questions")), "{\"classId\": %d, \"question\": \"%s\"}".formatted(maths, question)));
	}

	private ResultActions own(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/me/questions?classId=" + maths)));
	}

	private ResultActions report(String token, long id) throws Exception {
		return mvc.perform(as(token, post("/api/v1/me/questions/" + id + "/report")));
	}

	private ResultActions ofClass(String token) throws Exception {
		return mvc.perform(as(token, get("/api/v1/classes/" + maths + "/questions")));
	}

	private ResultActions correct(String token, long id, long version) throws Exception {
		return mvc.perform(json(as(token, put("/api/v1/questions/" + id + "/correction")),
				"{\"version\": %d, \"correction\": \"In fact\"}".formatted(version)));
	}
}
