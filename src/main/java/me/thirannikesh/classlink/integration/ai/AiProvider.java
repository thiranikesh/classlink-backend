package me.thirannikesh.classlink.integration.ai;

import java.util.Map;

import me.thirannikesh.classlink.entity.classes.Medium;

/** Calls the AI. Never call it inside a transaction: an answer can take many seconds. */
public interface AiProvider {

	/**
	 * Asks for an answer as JSON of the given schema. The language decides which model is used.
	 *
	 * @throws me.thirannikesh.classlink.exception.ClassLinkException when there is no usable answer
	 */
	Answer ask(Medium language, String instructions, String content, Map<String, Object> schema);

	record Answer(String json, int tokensIn, int tokensOut) {
	}
}
