package me.thirannikesh.classlink.dto.response.student;

import me.thirannikesh.classlink.entity.student.Relationship;

public record StudentParentResponse(long id, String fullName, String mobile, Relationship relationship,
		boolean primary, boolean passwordSet) {
}
