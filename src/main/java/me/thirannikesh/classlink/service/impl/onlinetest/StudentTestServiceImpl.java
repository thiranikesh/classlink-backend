package me.thirannikesh.classlink.service.impl.onlinetest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.StudentTestResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.StudentTestResponse.State;
import me.thirannikesh.classlink.dto.response.onlinetest.TestPaperResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestReviewResponse;
import me.thirannikesh.classlink.entity.exam.ExamStatus;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.onlinetest.TestAnswer;
import me.thirannikesh.classlink.entity.onlinetest.TestAttempt;
import me.thirannikesh.classlink.entity.onlinetest.TestQuestion;
import me.thirannikesh.classlink.entity.onlinetest.TestStatus;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.exam.ExamMarkRepository;
import me.thirannikesh.classlink.repository.onlinetest.OnlineTestRepository;
import me.thirannikesh.classlink.repository.onlinetest.TestAttemptRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.impl.student.OwnStudents;
import me.thirannikesh.classlink.service.onlinetest.StudentTestService;

@Service
@RequiredArgsConstructor
public class StudentTestServiceImpl implements StudentTestService {

	/** An answer sent in the last second may arrive a little late on a slow connection. */
	public static final Duration GRACE = Duration.ofSeconds(10);

	private final OnlineTestRepository tests;
	private final TestAttemptRepository attempts;
	private final EnrolmentRepository enrolments;
	private final ExamMarkRepository marks;
	private final OwnStudents ownStudents;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<StudentTestResponse> find(CurrentUser user, Pageable pageable) {
		Student student = findStudent(user);
		Page<OnlineTest> page = tests.findForStudent(student, clock.instant(), LocalDates.today(clock),
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
		List<Long> ids = page.stream().map(OnlineTest::getId).toList();
		Map<Long, TestAttempt> own = ids.isEmpty() ? Map.of()
				: attempts.findByStudentAndTestIdIn(student, ids).stream()
						.collect(Collectors.toMap(attempt -> attempt.getTest().getId(), attempt -> attempt));
		return PageResponse.of(page, test -> toResponse(test, own.get(test.getId())));
	}

	@Override
	@Transactional
	public TestPaperResponse start(CurrentUser user, long testId) {
		// The lock comes before any other read. A second click then waits, and sees the attempt of the first one.
		OnlineTest test = tests.findLocked(testId).filter(found -> found.getStatus() == TestStatus.OPENED)
				.orElseThrow(StudentTestServiceImpl::notFound);
		Student student = findStudent(user);
		Instant now = clock.instant();
		TestAttempt attempt = attempts.findByStudentAndTestId(student, testId).orElse(null);
		if (attempt == null) {
			if (!enrolments.attends(user.id(), test.getTuitionClass(), LocalDates.today(clock))) {
				throw notFound();
			}
			if (now.isBefore(test.getOpensAt())) {
				throw new ConflictException("TEST_NOT_OPEN", "This test is not open yet");
			}
			if (!now.isBefore(test.getClosesAt())) {
				throw new ConflictException("TEST_CLOSED", "This test is closed");
			}
			attempt = attempts.saveAndFlush(new TestAttempt(test, student, now));
		} else if (attempt.isOver(now)) {
			throw over();
		}
		Map<Long, Integer> choices = choicesOf(attempt);
		return new TestPaperResponse(testId, test.getTitle(), test.getTuitionClass().getName(),
				Duration.between(now, attempt.endsAt()).toSeconds(),
				test.getQuestions().stream()
						.map(question -> new TestPaperResponse.Question(question.getId(), question.getText(),
								question.getOptions(), question.getMarks(), choices.get(question.getId())))
						.toList());
	}

	@Override
	@Transactional
	public void answer(CurrentUser user, long testId, long questionId, int choice) {
		TestAttempt attempt = findAttempt(user, testId);
		if (attempt.isOver(clock.instant().minus(GRACE))) {
			throw over();
		}
		TestQuestion question = attempt.getTest().getQuestions().stream()
				.filter(found -> found.getId() == questionId).findFirst()
				.orElseThrow(StudentTestServiceImpl::notFound);
		if (choice >= question.getOptions().size()) {
			throw new BusinessRuleException("CORRECT_ANSWER_MISSING", "Choose one of the answers");
		}
		TestAnswer answer = attempt.getAnswers().stream()
				.filter(found -> found.getQuestion().getId() == questionId).findFirst().orElse(null);
		if (answer == null) {
			answer = new TestAnswer(attempt, question);
			attempt.getAnswers().add(answer);
		}
		answer.setChoice(choice);
	}

	@Override
	@Transactional
	public void submit(CurrentUser user, long testId) {
		TestAttempt attempt = findAttempt(user, testId);
		Instant now = clock.instant();
		if (attempt.getSubmittedAt() == null) {
			attempt.setSubmittedAt(now.isBefore(attempt.endsAt()) ? now : attempt.endsAt());
		}
	}

	@Override
	@Transactional(readOnly = true)
	public TestReviewResponse review(CurrentUser user, long testId) {
		Student student = findStudent(user);
		OnlineTest test = tests.findById(testId)
				.filter(found -> isPublished(found) && marks.existsByExamAndStudent(found.getExam(), student))
				.orElseThrow(StudentTestServiceImpl::notFound);
		Map<Long, Integer> choices = attempts.findByStudentAndTestId(student, testId)
				.map(StudentTestServiceImpl::choicesOf).orElse(Map.of());
		return new TestReviewResponse(testId, test.getTitle(), test.getTuitionClass().getName(),
				test.getQuestions().stream()
						.map(question -> new TestReviewResponse.Question(question.getId(), question.getText(),
								question.getOptions(), question.getMarks(), choices.get(question.getId()),
								question.getCorrectOption(), question.getExplanation()))
						.toList());
	}

	private Student findStudent(CurrentUser user) {
		return ownStudents.find(user, null);
	}

	private TestAttempt findAttempt(CurrentUser user, long testId) {
		return attempts.findLocked(user.id(), testId).orElseThrow(StudentTestServiceImpl::notFound);
	}

	private static Map<Long, Integer> choicesOf(TestAttempt attempt) {
		return attempt.getAnswers().stream()
				.collect(Collectors.toMap(answer -> answer.getQuestion().getId(), TestAnswer::getChoice));
	}

	private static boolean isPublished(OnlineTest test) {
		return test.getStatus() == TestStatus.OPENED && test.getExam() != null && test.getExam().getStatus() == ExamStatus.PUBLISHED;
	}

	private StudentTestResponse toResponse(OnlineTest test, TestAttempt attempt) {
		return new StudentTestResponse(test.getId(), test.getTuitionClass().getName(), test.getTitle(),
				test.getOpensAt(), test.getClosesAt(), test.getMinutes(), test.getQuestions().size(),
				test.totalMarks(), stateOf(test, attempt), isPublished(test));
	}

	private State stateOf(OnlineTest test, TestAttempt attempt) {
		Instant now = clock.instant();
		if (attempt != null) {
			return attempt.isOver(now) ? State.DONE : State.STARTED;
		}
		if (now.isBefore(test.getOpensAt())) {
			return State.SCHEDULED;
		}
		return now.isBefore(test.getClosesAt()) ? State.OPEN : State.MISSED;
	}

	private static ResourceNotFoundException notFound() {
		return new ResourceNotFoundException("TEST_NOT_FOUND", "The test was not found");
	}

	private static ConflictException over() {
		return new ConflictException("TEST_OVER", "This test is already finished");
	}
}
