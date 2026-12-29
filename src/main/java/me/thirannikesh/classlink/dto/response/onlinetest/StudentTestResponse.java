package me.thirannikesh.classlink.dto.response.onlinetest;

import java.time.Instant;

/** A test in the student's list. The answers can be seen once the marks are published. */
public record StudentTestResponse(long id, String className, String title, Instant opensAt, Instant closesAt,
		int minutes, int questionCount, int totalMarks, State state, boolean answersVisible) {

	public enum State {
		SCHEDULED, OPEN, STARTED, DONE, MISSED
	}
}
