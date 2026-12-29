package me.thirannikesh.classlink.dto.response.exam;

import java.math.BigDecimal;
import java.util.List;

/** An exam with the marks of every student, for staff only. The figures leave out absent students. */
public record ExamMarksResponse(ExamResponse exam, BigDecimal average, BigDecimal highest, BigDecimal lowest,
		List<Row> students) {

	/** Marks, grade and rank are null for a student who was absent or is not marked yet. */
	public record Row(long studentId, String studentNo, String fullName, BigDecimal marks, boolean absent,
			String grade, Integer rank) {
	}
}
