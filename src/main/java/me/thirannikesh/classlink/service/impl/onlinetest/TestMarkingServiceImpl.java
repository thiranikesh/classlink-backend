package me.thirannikesh.classlink.service.impl.onlinetest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.onlinetest.TestAttempt;
import me.thirannikesh.classlink.entity.onlinetest.TestStatus;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.exam.ExamMarkRepository;
import me.thirannikesh.classlink.repository.exam.ExamRepository;
import me.thirannikesh.classlink.repository.onlinetest.OnlineTestRepository;
import me.thirannikesh.classlink.repository.onlinetest.TestAttemptRepository;
import me.thirannikesh.classlink.service.onlinetest.TestMarkingService;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Saves the marks as a draft exam, so the teacher checks and publishes them like any others (TST-6). */
@Service
@RequiredArgsConstructor
public class TestMarkingServiceImpl implements TestMarkingService {

	private static final Logger log = LoggerFactory.getLogger(TestMarkingServiceImpl.class);

	private final OnlineTestRepository tests;
	private final TestAttemptRepository attempts;
	private final EnrolmentRepository enrolments;
	private final ExamRepository exams;
	private final ExamMarkRepository marks;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	public void markClosed() {
		for (Long instituteId : tests.findInstitutesWithWork()) {
			TenantContext.runAs(instituteId, () -> {
				for (Long testId : tests.findToMark(lastClosing())) {
					try {
						transaction.executeWithoutResult(status -> mark(testId));
					} catch (RuntimeException ex) {
						log.error("Marking test {} of institute {} failed", testId, instituteId, ex);
					}
				}
			});
		}
	}

	/** Waits until answers sent at the last moment have arrived. */
	private Instant lastClosing() {
		return clock.instant().minus(StudentTestServiceImpl.GRACE.multipliedBy(2));
	}

	private void mark(long testId) {
		OnlineTest test = tests.findLocked(testId).orElseThrow();
		if (test.getStatus() != TestStatus.OPENED || test.getExam() != null || test.getClosesAt().isAfter(lastClosing())) {
			// Marked, taken back or given more time since the list was read.
			return;
		}
		Exam exam = new Exam();
		exam.setTuitionClass(test.getTuitionClass());
		exam.setTitle(test.getTitle());
		exam.setExamDate(LocalDates.of(test.getClosesAt().minusMillis(1)));
		exam.setTotalMarks(test.totalMarks());
		exams.saveAndFlush(exam);

		Map<Long, ExamMark> results = new HashMap<>();
		// Everyone in the class on that day who did not take the test is absent.
		enrolments.findStudents(test.getTuitionClass(), exam.getExamDate(), exam.getExamDate())
				.forEach(student -> results.computeIfAbsent(student.getId(), id -> new ExamMark(exam, student))
						.setResult(null));
		for (TestAttempt attempt : attempts.findWithAnswers(test)) {
			int score = attempt.getAnswers().stream()
					.filter(answer -> answer.getChoice() == answer.getQuestion().getCorrectOption())
					.mapToInt(answer -> answer.getQuestion().getMarks()).sum();
			results.computeIfAbsent(attempt.getStudent().getId(), id -> new ExamMark(exam, attempt.getStudent()))
					.setResult(BigDecimal.valueOf(score));
			if (attempt.getSubmittedAt() == null) {
				attempt.setSubmittedAt(attempt.endsAt());
			}
		}
		marks.saveAll(results.values());
		test.setExam(exam);
		test.setUpdatedAt(clock.instant());
	}
}
