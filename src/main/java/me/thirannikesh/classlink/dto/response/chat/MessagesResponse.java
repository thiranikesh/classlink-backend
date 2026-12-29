package me.thirannikesh.classlink.dto.response.chat;

import java.time.Instant;
import java.util.List;

/** A conversation with some of its messages, oldest first. */
public record MessagesResponse(long id, long classId, String className, long studentId, String studentName,
		String parentName, String teacherName, boolean canWrite, long parentReadId, long teacherReadId,
		boolean hasEarlier, List<Message> messages) {

	public record Message(long id, boolean fromTeacher, String text, Instant sentAt) {
	}
}
