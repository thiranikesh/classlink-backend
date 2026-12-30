package me.thirannikesh.classlink.integration.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import me.thirannikesh.classlink.entity.classes.Medium;
import me.thirannikesh.classlink.exception.AnswerTooLongException;
import me.thirannikesh.classlink.exception.ClassLinkException;
import me.thirannikesh.classlink.exception.ExternalServiceException;
import me.thirannikesh.classlink.exception.LimitReachedException;
import tools.jackson.databind.JsonNode;

/** Groq, through its chat completions API. The models must support strict structured outputs. */
@Component
public class GroqAiProvider implements AiProvider {

	private static final Logger log = LoggerFactory.getLogger(GroqAiProvider.class);

	private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*\"(\\w{1,60})\"");

	private final RestClient client;
	private final String key;
	private final String model;
	/** The main model writes poor Sinhala. */
	private final String sinhalaModel;

	@Autowired
	public GroqAiProvider(@Value("${classlink.ai.groq-key}") String key, @Value("${classlink.ai.groq-model}") String model,
			@Value("${classlink.ai.groq-sinhala-model}") String sinhalaModel) {
		this(RestClient.builder().requestFactory(requestFactory()), key, model, sinhalaModel);
	}

	GroqAiProvider(RestClient.Builder builder, String key, String model, String sinhalaModel) {
		this.client = builder.baseUrl("https://api.groq.com/openai/v1").build();
		this.key = key.trim();
		this.model = model;
		this.sinhalaModel = sinhalaModel;
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		factory.setReadTimeout(Duration.ofSeconds(60));
		return factory;
	}

	@Override
	public Answer ask(Medium language, String instructions, String content, Map<String, Object> schema, int maxTokens) {
		if (key.isEmpty()) {
			throw notSetUp();
		}
		String chosen = language == Medium.SINHALA ? sinhalaModel : model;
		Map<String, Object> request = new HashMap<>(Map.of(
				"model", chosen,
				"messages", List.of(Map.of("role", "system", "content", instructions),
						Map.of("role", "user", "content", content)),
				"max_completion_tokens", maxTokens,
				"response_format", Map.of("type", "json_schema",
						"json_schema", Map.of("name", "answer", "strict", true, "schema", schema))));
		request.putAll(reasoning(chosen));
		JsonNode response;
		try {
			response = client.post().uri("/chat/completions").headers(headers -> headers.setBearerAuth(key))
					.body(request).retrieve().body(JsonNode.class);
		} catch (RestClientResponseException ex) {
			throw refused(ex);
		} catch (RestClientException ex) {
			log.warn("Groq could not be reached: {}", ex.getMessage());
			throw unavailable();
		}
		JsonNode choice = response == null ? null : response.path("choices").path(0);
		if (choice != null && "length".equals(choice.path("finish_reason").asString(""))) {
			throw new AnswerTooLongException(tokens(response, "prompt_tokens"), tokens(response, "completion_tokens"));
		}
		if (choice == null || !"stop".equals(choice.path("finish_reason").asString(""))) {
			log.warn("Groq gave no complete answer");
			throw unavailable();
		}
		return new Answer(choice.path("message").path("content").asString(""), tokens(response, "prompt_tokens"),
				tokens(response, "completion_tokens"));
	}

	private static int tokens(JsonNode response, String name) {
		return response.path("usage").path(name).asInt(0);
	}

	/** The models differ here. Others answer directly, because their thinking would use up the tokens of the answer. */
	private static Map<String, Object> reasoning(String model) {
		return model.startsWith("openai/gpt-oss") ? Map.of("reasoning_effort", "low", "include_reasoning", false)
				: Map.of("reasoning_effort", "none");
	}

	private static ClassLinkException refused(RestClientResponseException ex) {
		int status = ex.getStatusCode().value();
		// Never the whole body: it can hold what the AI wrote about a student's question.
		log.warn("Groq refused the request with status {} and code {}", status, errorCode(ex));
		if (status == 401 || status == 403) {
			return notSetUp();
		}
		if (status == 429) {
			return new LimitReachedException("AI_BUSY", "The AI is busy. Try again in a minute", retryAfter(ex));
		}
		return unavailable();
	}

	private static String errorCode(RestClientResponseException ex) {
		Matcher code = ERROR_CODE.matcher(ex.getResponseBodyAsString());
		return code.find() ? code.group(1) : "unknown";
	}

	private static Duration retryAfter(RestClientResponseException ex) {
		HttpHeaders headers = ex.getResponseHeaders();
		String seconds = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
		return Duration.ofSeconds(seconds != null && seconds.matches("\\d{1,6}") ? Long.parseLong(seconds) : 60);
	}

	private static ExternalServiceException notSetUp() {
		return new ExternalServiceException("AI_NOT_SET_UP", "The AI key is missing or not accepted");
	}

	private static ExternalServiceException unavailable() {
		return new ExternalServiceException("AI_UNAVAILABLE", "The AI did not answer. Try again shortly");
	}
}
