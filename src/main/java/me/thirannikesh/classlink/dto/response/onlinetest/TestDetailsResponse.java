package me.thirannikesh.classlink.dto.response.onlinetest;

import java.util.List;

/** For staff only, because it holds the correct answers. */
public record TestDetailsResponse(TestResponse test, List<Question> questions) {

	public record Question(long id, String text, List<String> options, int correctOption, int marks,
			String explanation) {
	}
}
