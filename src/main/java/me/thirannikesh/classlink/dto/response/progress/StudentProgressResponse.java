package me.thirannikesh.classlink.dto.response.progress;

import java.time.LocalDate;
import java.util.List;

import me.thirannikesh.classlink.dto.response.onlinetest.TestReviewResponse.Question;

/** One student in one class of the teacher. The marks themselves come from the results of the student. */
public record StudentProgressResponse(long classId, String className, ProgressRow progress, List<TestMistakes> tests,
		long questionsAsked) {

	/** The questions of an online test that the student got wrong or did not answer. */
	public record TestMistakes(long testId, String title, LocalDate date, int questionCount, List<Question> wrong) {
	}
}
