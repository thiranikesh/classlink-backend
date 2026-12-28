package me.thirannikesh.classlink.dto.response.classes;

import java.time.LocalDate;

public record EnrolmentResponse(long id, long studentId, String studentNo, String studentName, int grade,
		LocalDate startDate, LocalDate endDate) {
}
