package me.thirannikesh.classlink.dto.response.onlinetest;

import java.util.List;

/** What a student gets while working. It must never hold the correct answers. */
public record TestPaperResponse(long id, String title, String className, long secondsLeft, List<Question> questions) {

	/** The choice is null until the student answers. */
	public record Question(long id, String text, List<String> options, int marks, Integer choice) {
	}
}
