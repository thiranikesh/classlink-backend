package me.thirannikesh.classlink.classes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.jayway.jsonpath.JsonPath;

import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.ai.AiFeature;
import me.thirannikesh.classlink.entity.classes.Medium;
import me.thirannikesh.classlink.exception.ExternalServiceException;
import me.thirannikesh.classlink.exception.LimitReachedException;
import me.thirannikesh.classlink.integration.ai.AiProvider;
import me.thirannikesh.classlink.service.ai.AiUsageService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Questions suggested by the AI. The AI itself is replaced. */
class AiQuestionTests extends ClassTestBase {

	@Autowired
	private AiUsageService usage;

	private String teacherToken;
	private long test;

	@BeforeEach
	void createTest() throws Exception {
		limit(5);
		teacherToken = tokenOf(institute, teacher);
		long maths = newClass("Secret class name", teacher, 30);
		test = read(mvc.perform(json(as(teacherToken, post("/api/v1/classes/" + maths + "/tests")), """
				{"version": 0, "title": "Quiz", "opensAt": "%s", "closesAt": "%s", "minutes": 30, "questions":
				 [{"text": "Old  question?", "options": ["1", "2"], "correctOption": 0, "marks": 1, "explanation": null}]}"""
				.formatted(Instant.now(), Instant.now().plus(Duration.ofDays(1))))).andExpect(status().isCreated()), "$.test.id");
	}

	@Test
	void onlyUsableQuestionsAreSuggestedAndNothingIsSaved() throws Exception {
		answer(question("New?", "right", "a", "b", "c"), question("old question?", "right", "a", "b", "c"),
				question("Same answers?", "right", "Right", "b", "c"), question("Empty?", "right", " ", "b", "c"),
				question("new? ", "right", "a", "b", "c"), question("Second?", "right", "a", "b", "c"));
		String body = suggest(teacherToken, 10).andExpect(status().isOk()).andExpect(jsonPath("$.questions.length()").value(2))
				.andExpect(jsonPath("$.questions[1].text").value("Second?")).andReturn().getResponse().getContentAsString();
		int correct = JsonPath.read(body, "$.questions[0].correctOption");
		assertThat(JsonPath.<String>read(body, "$.questions[0].options[" + correct + "]")).isEqualTo("right");
		assertThat(count("test_question where test_id = ?", test)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select tokens_out from ai_usage where institute_id = ?", Integer.class, institute.getId()))
				.isEqualTo(20);
	}

	@Test
	void theAiIsToldOnlyTheTopicAndTheLevel() throws Exception {
		answer(question("New?", "right", "a", "b", "c"), question("Second?", "right", "a", "b", "c"));
		suggest(teacherToken, 1).andExpect(status().isOk()).andExpect(jsonPath("$.questions.length()").value(1));
		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> rules = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<Map<String, Object>> schema = ArgumentCaptor.captor();
		verify(aiProvider).ask(eq(Medium.SINHALA), rules.capture(), prompt.capture(), schema.capture(), anyInt());
		assertThat(rules.getValue()).contains("පාසල් පෙළපොත්");
		assertThat(JsonPath.<Map<String, Object>>read(schema.getValue(), "$.properties.questions.items.properties").keySet())
				.containsExactly("question", "explanation", "correctAnswer", "wrongAnswer1", "wrongAnswer2", "wrongAnswer3");
		assertThat(prompt.getValue()).isEqualTo("""
				Subject: Maths
				Grade: 10
				Topic: Fractions
				Difficulty: easy
				Language: Sinhala (සිංහල)
				Number of questions: 3""");
	}

	@Test
	void failuresAreNotCounted() throws Exception {
		when(aiProvider.ask(any(), any(), any(), any(), anyInt())).thenThrow(new ExternalServiceException("AI_UNAVAILABLE", "No answer"));
		suggest(teacherToken, 10).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
		assertThat(count("ai_usage where institute_id = ?", institute.getId())).isZero();
	}

	@Test
	void unreadableAndEmptyAnswersAreExplained() throws Exception {
		answer();
		suggest(teacherToken, 10).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AI_NO_QUESTIONS"));
		int counted = count("ai_usage where institute_id = ?", institute.getId());
		for (String unreadable : new String[] { "{\"questions\": [", "", "null", "{}" }) {
			when(aiProvider.ask(any(), any(), any(), any(), anyInt())).thenReturn(new AiProvider.Answer(unreadable, 1, 1));
			suggest(teacherToken, 10).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
		}
		assertThat(count("ai_usage where institute_id = ?", institute.getId())).isEqualTo(counted);
	}

	@Test
	void theMonthlyLimitHoldsForRequestsAtTheSameMoment() throws Exception {
		limit(2);
		answer(question("New?", "right", "a", "b", "c"));
		List<Boolean> allowed = IntStream.range(0, 4).parallel().mapToObj(i -> TenantContext.callAs(institute.getId(), () -> {
			try {
				usage.start(teacher, AiFeature.TEST_QUESTIONS);
				return true;
			} catch (LimitReachedException ex) {
				return false;
			}
		})).sorted().toList();
		assertThat(allowed).containsExactly(false, false, true, true);
		suggest(teacherToken, 10).andExpect(jsonPath("$.code").value("AI_LIMIT"));
		// The server stopped during these two, so they never finished.
		jdbc.update("update ai_usage set created_at = date_sub(created_at, interval 6 minute) where institute_id = ?", institute.getId());
		suggest(teacherToken, 10).andExpect(status().isOk());
		jdbc.update("update ai_usage set finished_at = now() where institute_id = ?", institute.getId());
		jdbc.update("update ai_usage set created_at = now() where institute_id = ?", institute.getId());
		suggest(teacherToken, 10).andExpect(jsonPath("$.code").value("AI_LIMIT"));
		jdbc.update("update ai_usage set created_at = date_sub(created_at, interval 32 day) where institute_id = ?", institute.getId());
		suggest(teacherToken, 10).andExpect(status().isOk());

		// Another institute has its own count.
		use(newInstitute());
		createTest();
		suggest(teacherToken, 10).andExpect(status().isOk());
	}

	@Test
	void oneTeacherCannotKeepTheAiBusy() throws Exception {
		when(aiProvider.ask(any(), any(), any(), any(), anyInt())).thenThrow(new ExternalServiceException("AI_UNAVAILABLE", "No answer"));
		for (int i = 0; i < 5; i++) {
			suggest(teacherToken, 10).andExpect(status().isServiceUnavailable());
		}
		suggest(teacherToken, 10).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("AI_BUSY"));
	}

	@Test
	void theAiIsNotCalledInsideATransaction() throws Exception {
		when(aiProvider.ask(any(), any(), any(), any(), anyInt())).thenAnswer(call -> {
			assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
			return new AiProvider.Answer("{\"questions\": [%s]}".formatted(question("New?", "right", "a", "b", "c")), 1, 1);
		});
		suggest(teacherToken, 10).andExpect(status().isOk());
	}

	@Test
	void onlyTheTeacherOfTheClassMayAskAndOnlyForADraft() throws Exception {
		for (Role role : new Role[] { Role.OWNER, Role.OFFICE, Role.STUDENT, Role.PARENT }) {
			suggest(tokenFor(institute, role), 10).andExpect(status().isForbidden());
		}
		suggest(tokenFor(institute, Role.TEACHER), 10).andExpect(status().isNotFound());
		suggest(tokenFor(newInstitute(), Role.TEACHER), 10).andExpect(status().isNotFound());
		suggest(teacherToken, 11).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		mvc.perform(json(as(teacherToken, post("/api/v1/tests/" + test + "/open")), "{\"version\": 0}")).andExpect(status().isOk());
		suggest(teacherToken, 10).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_OPENED"));
		verify(aiProvider, never()).ask(any(), any(), any(), any(), anyInt());
		assertThat(count("ai_usage where institute_id = ?", institute.getId())).isZero();
	}

	private void limit(int requests) {
		jdbc.update("update institute set ai_limit = ? where id = ?", requests, institute.getId());
	}

	private ResultActions suggest(String token, int count) throws Exception {
		return mvc.perform(json(as(token, post("/api/v1/tests/" + test + "/ai-questions")),
				"{\"topic\": \" Fractions \", \"language\": \"SINHALA\", \"difficulty\": \"EASY\", \"count\": %d}".formatted(count)));
	}

	private void answer(String... questions) {
		when(aiProvider.ask(any(), any(), any(), any(), anyInt()))
				.thenReturn(new AiProvider.Answer("{\"questions\": [%s]}".formatted(String.join(",", questions)), 10, 20));
	}

	private static String question(String text, String correct, String... wrong) {
		return """
				{"question": "%s", "explanation": "Because", "correctAnswer": "%s", "wrongAnswer1": "%s", "wrongAnswer2": "%s",
				 "wrongAnswer3": "%s"}""".formatted(text, correct, wrong[0], wrong[1], wrong[2]);
	}
}
