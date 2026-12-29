package me.thirannikesh.classlink.integration.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import me.thirannikesh.classlink.entity.classes.Medium;
import me.thirannikesh.classlink.exception.ClassLinkException;
import me.thirannikesh.classlink.exception.LimitReachedException;

class GroqAiProviderTests {

	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer groq = MockRestServiceServer.bindTo(builder).build();
	private final GroqAiProvider provider = new GroqAiProvider(builder, "test-key", "openai/gpt-oss-120b",
			"sinhala-model");

	private AiProvider.Answer ask() {
		return provider.ask(Medium.ENGLISH, "Rules", "Topic", Map.of("type", "object"));
	}

	@Test
	void theAnswerAndItsTokensAreRead() {
		groq.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
				.andExpect(header("Authorization", "Bearer test-key")).andExpect(jsonPath("$.model").value("openai/gpt-oss-120b"))
				.andExpect(jsonPath("$.include_reasoning").value(false))
				.andExpect(jsonPath("$.response_format.json_schema.strict").value(true))
				.andExpect(jsonPath("$.messages[1].content").value("Topic")).andRespond(withSuccess("""
						{"choices": [{"finish_reason": "stop", "message": {"content": "{\\"a\\": 1}"}}],
						 "usage": {"prompt_tokens": 12, "completion_tokens": 34}}""", MediaType.APPLICATION_JSON));
		assertThat(ask()).isEqualTo(new AiProvider.Answer("{\"a\": 1}", 12, 34));
	}

	@ParameterizedTest
	@CsvSource({ "401, AI_NOT_SET_UP", "400, AI_UNAVAILABLE", "503, AI_UNAVAILABLE", "429, AI_BUSY" })
	void refusalsBecomeClearErrors(int status, String code) {
		groq.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
				.andRespond(withStatus(HttpStatus.valueOf(status)).header("Retry-After", "7").body("{}"));
		assertThatThrownBy(this::ask).isInstanceOfSatisfying(ClassLinkException.class, ex -> {
			assertThat(ex.getCode()).isEqualTo(code);
			if (ex instanceof LimitReachedException limit) {
				assertThat(limit.getRetryAfter()).isEqualTo(Duration.ofSeconds(7));
			}
		});
	}

	@Test
	void anAnswerThatWasCutOffIsRefused() {
		groq.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(
				"{\"choices\": [{\"finish_reason\": \"length\", \"message\": {\"content\": \"{\"}}]}",
				MediaType.APPLICATION_JSON));
		assertThatThrownBy(this::ask).isInstanceOfSatisfying(ClassLinkException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("AI_TOO_LONG"));
	}

	@Test
	void sinhalaHasItsOwnModel() {
		groq.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
				.andExpect(jsonPath("$.model").value("sinhala-model")).andExpect(jsonPath("$.reasoning_effort").value("none"))
				.andExpect(jsonPath("$.include_reasoning").doesNotExist()).andRespond(withSuccess(
						"{\"choices\": [{\"finish_reason\": \"stop\", \"message\": {\"content\": \"{}\"}}]}",
						MediaType.APPLICATION_JSON));
		assertThat(provider.ask(Medium.SINHALA, "Rules", "Topic", Map.of()).json()).isEqualTo("{}");
	}

	@Test
	void withoutAKeyNothingIsSent() {
		GroqAiProvider withoutKey = new GroqAiProvider(builder, " ", "some-model", "sinhala-model");
		assertThatThrownBy(() -> withoutKey.ask(Medium.ENGLISH, "Rules", "Topic", Map.of())).isInstanceOfSatisfying(
				ClassLinkException.class, ex -> assertThat(ex.getCode()).isEqualTo("AI_NOT_SET_UP"));
		groq.verify();
	}
}
