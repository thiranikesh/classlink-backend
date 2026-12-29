package me.thirannikesh.classlink.service.impl.exam;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;

/** Calculates ranks, grades and the average from the marks of one exam. Absent students are left out. */
final class ExamFigures {

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private final List<ExamMark> ranked;
	private final Map<Long, Integer> ranks = new HashMap<>();

	ExamFigures(List<ExamMark> marks) {
		ranked = marks.stream().filter(mark -> !mark.isAbsent())
				.sorted(Comparator.comparing(ExamMark::getMarks).reversed()
						.thenComparing(mark -> mark.getStudent().getFullName())
						.thenComparing(mark -> mark.getStudent().getId()))
				.toList();
		// Equal marks share a rank and the next one is skipped: 1, 2, 2, 4 (EXM-7).
		BigDecimal previous = null;
		int rank = 0;
		for (int i = 0; i < ranked.size(); i++) {
			BigDecimal marksHere = ranked.get(i).getMarks();
			if (previous == null || marksHere.compareTo(previous) != 0) {
				rank = i + 1;
			}
			ranks.put(ranked.get(i).getStudent().getId(), rank);
			previous = marksHere;
		}
	}

	/** Best marks first. */
	List<ExamMark> ranked() {
		return ranked;
	}

	/** Null when the student was absent. */
	Integer rankOf(ExamMark mark) {
		return ranks.get(mark.getStudent().getId());
	}

	/** Null when nobody has marks. */
	BigDecimal average() {
		return ranked.isEmpty() ? null : ranked.stream().map(ExamMark::getMarks).reduce(BigDecimal.ZERO, BigDecimal::add)
				.divide(BigDecimal.valueOf(ranked.size()), 1, RoundingMode.HALF_UP);
	}

	BigDecimal highest() {
		return ranked.isEmpty() ? null : ranked.get(0).getMarks();
	}

	BigDecimal lowest() {
		return ranked.isEmpty() ? null : ranked.get(ranked.size() - 1).getMarks();
	}

	/** The percentage is not rounded, so 74.99% does not become the grade that starts at 75% (EXM-5). */
	static String grade(BigDecimal marks, int totalMarks, List<GradeBoundary> highestFirst) {
		if (marks == null) {
			return null;
		}
		BigDecimal scaled = marks.multiply(HUNDRED);
		return highestFirst.stream()
				.filter(grade -> scaled.compareTo(BigDecimal.valueOf((long) grade.getMinPercentage() * totalMarks)) >= 0)
				.map(GradeBoundary::getGrade).filter(Objects::nonNull).findFirst().orElse(null);
	}
}
