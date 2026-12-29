package me.thirannikesh.classlink.dto.response.classes;

import me.thirannikesh.classlink.entity.classes.ClassStatus;

/** A class as its teacher and students see it, without the fee or the number of students. */
public record MyClassResponse(long id, String name, String subject, int grade, String teacherName,
		ClassStatus status) {
}
