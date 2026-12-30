package me.thirannikesh.classlink.dto.response.classes;

/** A child whose timetable a parent can open. */
public record ChildResponse(long id, String studentNo, String fullName, int grade) {
}
