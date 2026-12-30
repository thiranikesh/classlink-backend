package me.thirannikesh.classlink.dto.response.exam;

import java.time.Instant;
import java.time.LocalDate;

import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamStatus;

public record ExamResponse(long id, long version, long classId, String className, String title, LocalDate examDate,
		int totalMarks, ExamStatus status, Instant publishedAt) {

	public static ExamResponse of(Exam exam) {
		return new ExamResponse(exam.getId(), exam.getVersion(), exam.getTuitionClass().getId(),
				exam.getTuitionClass().getName(), exam.getTitle(), exam.getExamDate(), exam.getTotalMarks(),
				exam.getStatus(), exam.getPublishedAt());
	}
}
