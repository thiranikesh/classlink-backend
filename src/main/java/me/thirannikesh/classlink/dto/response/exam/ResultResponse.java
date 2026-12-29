package me.thirannikesh.classlink.dto.response.exam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * One published result of one student. Nothing here identifies another student, except the names and marks of the
 * first three places when the institute shows ranks (EXM-6).
 */
public record ResultResponse(long examId, long classId, String className, String title, LocalDate examDate,
		int totalMarks, BigDecimal marks, boolean absent, String grade, BigDecimal average, Integer rank,
		Integer ranked, List<Place> topThree) {

	/** Students with equal marks share a place, so there can be more than three. */
	public record Place(int rank, String name, BigDecimal marks, boolean own) {
	}
}
