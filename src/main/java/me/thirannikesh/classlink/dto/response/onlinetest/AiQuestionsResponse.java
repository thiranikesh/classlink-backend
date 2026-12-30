package me.thirannikesh.classlink.dto.response.onlinetest;

import java.util.List;

/** Questions the AI suggests. They are not saved: the teacher decides what goes into the test. */
public record AiQuestionsResponse(List<Question> questions) {

	public record Question(String text, List<String> options, int correctOption, String explanation) {
	}
}
