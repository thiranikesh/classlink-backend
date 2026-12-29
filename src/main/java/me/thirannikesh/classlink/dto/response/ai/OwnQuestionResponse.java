package me.thirannikesh.classlink.dto.response.ai;

import java.time.Instant;

import me.thirannikesh.classlink.entity.ai.AnswerKind;

/** What the student sees. */
public record OwnQuestionResponse(long id, String question, AnswerKind kind, String answer, boolean reported,
		String correction, Instant createdAt) {
}
