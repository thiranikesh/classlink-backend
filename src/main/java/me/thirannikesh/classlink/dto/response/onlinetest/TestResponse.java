package me.thirannikesh.classlink.dto.response.onlinetest;

import java.time.Instant;

/** A test as staff see it. The exam is there once the test has been marked. */
public record TestResponse(long id, long version, long classId, String className, String title, Instant opensAt,
		Instant closesAt, int minutes, State state, int questionCount, int totalMarks, long started, long submitted,
		Long examId) {

	public enum State {
		DRAFT, SCHEDULED, OPEN, CLOSED, MARKED
	}
}
