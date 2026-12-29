package me.thirannikesh.classlink.dto.response.progress;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The students who are in the class now, with those who need help first. Exams are oldest first. */
public record ClassProgressResponse(BigDecimal average, BigDecimal participation, int needHelp, List<ExamPoint> exams,
		List<ProgressRow> students) {

	/** The average of everyone who sat the exam, as a percentage. Null when nobody did. */
	public record ExamPoint(long examId, String title, LocalDate examDate, BigDecimal average) {
	}
}
