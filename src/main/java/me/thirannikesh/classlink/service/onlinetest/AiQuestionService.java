package me.thirannikesh.classlink.service.onlinetest;

import me.thirannikesh.classlink.dto.request.onlinetest.AiQuestionsRequest;
import me.thirannikesh.classlink.dto.response.onlinetest.AiQuestionsResponse;
import me.thirannikesh.classlink.security.CurrentUser;

public interface AiQuestionService {

	/** Asks the AI for multiple-choice questions about a topic, for a test that is not open yet. */
	AiQuestionsResponse suggest(CurrentUser user, long testId, AiQuestionsRequest request);
}
