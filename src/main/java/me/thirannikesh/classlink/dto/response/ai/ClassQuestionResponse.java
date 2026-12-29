package me.thirannikesh.classlink.dto.response.ai;

import java.time.Instant;

import me.thirannikesh.classlink.entity.ai.AnswerKind;

/** What the teacher of the class sees. */
public record ClassQuestionResponse(long id, long version, String studentName, String studentNo, String question,
		AnswerKind kind, String answer, boolean reported, String correction, Instant createdAt) {
}
