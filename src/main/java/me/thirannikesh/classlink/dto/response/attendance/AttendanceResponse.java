package me.thirannikesh.classlink.dto.response.attendance;

import java.time.LocalDateTime;
import java.util.List;

import me.thirannikesh.classlink.entity.attendance.AttendanceStatus;

/** Everyone enrolled on the day of a class. The status is null for a student who has not arrived yet. */
public record AttendanceResponse(String className, LocalDateTime startsAt, LocalDateTime endsAt,
		List<Row> students) {

	public record Row(long studentId, String studentNo, String studentName, AttendanceStatus status,
			LocalDateTime arrivedAt, LocalDateTime leftAt, boolean leftEarly, String reason) {
	}
}
