package me.thirannikesh.classlink.service.impl.progress;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import me.thirannikesh.classlink.dto.response.progress.HelpReason;
import me.thirannikesh.classlink.dto.response.progress.ProgressRow;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.student.Student;

/** Percentages have one decimal. The rules use these rounded numbers, so they always agree with the screen. */
final class ProgressFigures {

	private static final BigDecimal LOW_AVERAGE = BigDecimal.valueOf(40);
	private static final BigDecimal BIG_DROP = BigDecimal.valueOf(-15);
	private static final int RECENT_EXAMS = 3;
	private static final int TOO_MANY_MISSED = 2;

	private ProgressFigures() {
	}

	/** Give the student's published marks in the class, oldest first. */
	static ProgressRow row(Student student, List<ExamMark> marks) {
		List<BigDecimal> taken = percentages(marks);
		BigDecimal average = average(taken);
		BigDecimal latest = taken.isEmpty() ? null : taken.get(taken.size() - 1);
		BigDecimal change = taken.size() < 2 ? null : latest.subtract(average(taken.subList(0, taken.size() - 1)));
		return new ProgressRow(student.getId(), student.getStudentNo(), student.getFullName(), average, latest, change,
				taken.size(), marks.size() - taken.size(), reasons(marks, average, change));
	}

	private static List<HelpReason> reasons(List<ExamMark> marks, BigDecimal average, BigDecimal change) {
		List<HelpReason> reasons = new ArrayList<>();
		if (average != null && average.compareTo(LOW_AVERAGE) < 0) {
			reasons.add(HelpReason.LOW_AVERAGE);
		}
		if (change != null && change.compareTo(BIG_DROP) <= 0) {
			reasons.add(HelpReason.FALLING);
		}
		List<ExamMark> recent = marks.subList(Math.max(0, marks.size() - RECENT_EXAMS), marks.size());
		if (recent.stream().filter(ExamMark::isAbsent).count() >= TOO_MANY_MISSED) {
			reasons.add(HelpReason.MISSED_EXAMS);
		}
		return reasons;
	}

	/** Without the exams the student missed. */
	static List<BigDecimal> percentages(Collection<ExamMark> marks) {
		return marks.stream().filter(mark -> !mark.isAbsent())
				.map(mark -> percentage(mark.getMarks(), mark.getExam().getTotalMarks())).toList();
	}

	static BigDecimal percentage(BigDecimal part, long total) {
		return part.multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
	}

	/** Null when there is nothing to average. */
	static BigDecimal average(Collection<BigDecimal> values) {
		return values.isEmpty() ? null : values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
				.divide(BigDecimal.valueOf(values.size()), 1, RoundingMode.HALF_UP);
	}
}
