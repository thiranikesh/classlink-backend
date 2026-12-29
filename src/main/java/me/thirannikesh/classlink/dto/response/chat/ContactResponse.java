package me.thirannikesh.classlink.dto.response.chat;

import me.thirannikesh.classlink.entity.student.Relationship;

/** Someone the user may write to. The conversation is null when there is none yet. No phone numbers. */
public record ContactResponse(long classId, String className, long studentId, String studentName, long parentId,
		String parentName, Relationship relationship, boolean parentJoined, String teacherName, Long conversationId) {
}
