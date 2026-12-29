package me.thirannikesh.classlink.dto.response.chat;

import java.time.Instant;

/** One line in the list. The owner does not get the last text, because reading messages is recorded. */
public record ConversationResponse(long id, String className, String studentName, String parentName,
		String teacherName, String lastText, boolean lastFromTeacher, Instant lastMessageAt, long unread) {
}
