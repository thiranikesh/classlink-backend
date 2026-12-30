package me.thirannikesh.classlink.dto.response.onlinetest;

import java.util.List;

/** The student's answers next to the correct ones, after the marks are published (TST-8). */
public record TestReviewResponse(long id, String title, String className, List<Question> questions) {

	public record Question(long id, String text, List<String> options, int marks, Integer choice, int correctOption,
			String explanation) {
	}
}
