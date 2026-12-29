package me.thirannikesh.classlink.service.impl.onlinetest;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.onlinetest.QuestionRequest;
import me.thirannikesh.classlink.dto.request.onlinetest.TestClosingRequest;
import me.thirannikesh.classlink.dto.request.onlinetest.TestRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestDetailsResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestResponse.State;
import me.thirannikesh.classlink.dto.response.onlinetest.TestResponse;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamStatus;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.onlinetest.TestQuestion;
import me.thirannikesh.classlink.entity.onlinetest.TestStatus;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.exam.ExamMarkRepository;
import me.thirannikesh.classlink.repository.exam.ExamRepository;
import me.thirannikesh.classlink.repository.onlinetest.OnlineTestRepository;
import me.thirannikesh.classlink.repository.onlinetest.TestAttemptRepository.AttemptCount;
import me.thirannikesh.classlink.repository.onlinetest.TestAttemptRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.onlinetest.OnlineTestService;

@Service
@RequiredArgsConstructor
public class OnlineTestServiceImpl implements OnlineTestService {

	private final OnlineTestRepository tests;
	private final TestAttemptRepository attempts;
	private final TuitionClassRepository classes;
	private final ExamRepository exams;
	private final ExamMarkRepository marks;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<TestResponse> findByClass(CurrentUser user, long classId, Pageable pageable) {
		findClass(user, classId);
		// Always newest first, whatever order the request asks for.
		Page<OnlineTest> page = tests.findByTuitionClassIdOrderByOpensAtDescIdDesc(classId,
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
		Map<Long, AttemptCount> counts = countAttempts(page.getContent());
		return PageResponse.of(page, test -> toResponse(test, counts.get(test.getId())));
	}

	@Override
	@Transactional(readOnly = true)
	public TestDetailsResponse get(CurrentUser user, long id) {
		return toDetails(open(user, tests.findById(id)));
	}

	@Override
	@Transactional
	public TestDetailsResponse create(CurrentUser user, long classId, TestRequest request) {
		OnlineTest test = new OnlineTest();
		test.setTuitionClass(findClass(user, classId));
		return save(test, request);
	}

	@Override
	@Transactional
	public TestDetailsResponse update(CurrentUser user, long id, TestRequest request) {
		OnlineTest test = findToChange(user, id, request.version());
		if (test.getStatus() == TestStatus.OPENED) {
			// A student who starts waits for the lock on the test, so everyone gets the same questions.
			refuseAfterStart(test);
			requireFuture(test.getClosesAt());
			requireFuture(request.closesAt());
			if (request.questions().isEmpty()) {
				throw questionsMissing();
			}
		}
		return save(test, request);
	}

	@Override
	@Transactional
	public void delete(CurrentUser user, long id) {
		OnlineTest test = open(user, tests.findLocked(id));
		if (attempts.existsByTest(test)) {
			throw started();
		}
		Exam exam = test.getExam();
		tests.delete(test);
		if (exam != null) {
			// Nobody took the test, so its marks only say that everyone was absent.
			tests.flush();
			deleteDraft(exam.getId());
		}
	}

	private void deleteDraft(long examId) {
		Exam exam = exams.findLocked(examId).orElseThrow();
		if (exam.getStatus() != ExamStatus.DRAFT) {
			throw new ConflictException("EXAM_PUBLISHED", "The marks are already published");
		}
		marks.deleteAll(marks.findByExams(List.of(examId)));
		marks.flush();
		exams.delete(exam);
	}

	@Override
	@Transactional
	public TestDetailsResponse open(CurrentUser user, long id, long version) {
		OnlineTest test = findToChange(user, id, version);
		if (test.getStatus() != TestStatus.DRAFT) {
			throw new ConflictException("TEST_OPENED", "The class already has this test");
		}
		if (test.getQuestions().isEmpty()) {
			throw questionsMissing();
		}
		requireFuture(test.getClosesAt());
		test.setStatus(TestStatus.OPENED);
		return saveChanged(test);
	}

	@Override
	@Transactional
	public TestDetailsResponse takeBack(CurrentUser user, long id, long version) {
		OnlineTest test = findToChange(user, id, version);
		refuseAfterStart(test);
		test.setStatus(TestStatus.DRAFT);
		return saveChanged(test);
	}

	@Override
	@Transactional
	public TestDetailsResponse changeClosing(CurrentUser user, long id, TestClosingRequest request) {
		OnlineTest test = findToChange(user, id, request.version());
		// Students were told the test is over, and it may be marked at any moment.
		requireFuture(test.getClosesAt());
		requireFuture(request.closesAt());
		checkTimes(test.getOpensAt(), request.closesAt());
		test.setClosesAt(request.closesAt());
		return saveChanged(test);
	}

	private TestDetailsResponse save(OnlineTest test, TestRequest request) {
		checkTimes(request.opensAt(), request.closesAt());
		test.setTitle(request.title().trim());
		test.setOpensAt(request.opensAt());
		test.setClosesAt(request.closesAt());
		test.setMinutes(request.minutes());
		test.getQuestions().clear();
		for (QuestionRequest item : request.questions()) {
			if (item.correctOption() >= item.options().size()) {
				throw new BusinessRuleException("CORRECT_ANSWER_MISSING", "Choose the correct answer");
			}
			TestQuestion question = new TestQuestion(test, test.getQuestions().size());
			question.setText(item.text().trim());
			question.setOptions(item.options().stream().map(String::trim).toList());
			question.setCorrectOption(item.correctOption());
			question.setMarks(item.marks());
			question.setExplanation(
					item.explanation() == null || item.explanation().isBlank() ? null : item.explanation().trim());
			test.getQuestions().add(question);
		}
		return saveChanged(test);
	}

	private TestDetailsResponse saveChanged(OnlineTest test) {
		test.setUpdatedAt(clock.instant());
		return toDetails(tests.saveAndFlush(test));
	}

	private OnlineTest findToChange(CurrentUser user, long id, Long version) {
		OnlineTest test = open(user, tests.findLocked(id));
		if (!Objects.equals(test.getVersion(), version)) {
			throw new ConflictException("RECORD_CHANGED", "Someone else changed this record. Reload it and try again");
		}
		return test;
	}

	private void refuseAfterStart(OnlineTest test) {
		if (test.getExam() != null || attempts.existsByTest(test)) {
			throw started();
		}
	}

	private static BusinessRuleException questionsMissing() {
		return new BusinessRuleException("QUESTIONS_MISSING", "Add at least one question first");
	}

	private static ConflictException started() {
		return new ConflictException("TEST_STARTED", "Students have already started this test");
	}

	private void requireFuture(Instant closesAt) {
		if (!closesAt.isAfter(clock.instant())) {
			throw new ConflictException("TEST_CLOSED", "The closing time has passed");
		}
	}

	private static void checkTimes(Instant opensAt, Instant closesAt) {
		if (!closesAt.isAfter(opensAt)) {
			throw new BusinessRuleException("TEST_TIMES", "The test must close after it opens");
		}
	}

	private static OnlineTest open(CurrentUser user, Optional<OnlineTest> found) {
		return found.filter(test -> mayOpen(user, test.getTuitionClass()))
				.orElseThrow(() -> new ResourceNotFoundException("TEST_NOT_FOUND", "The test was not found"));
	}

	private TuitionClass findClass(CurrentUser user, long classId) {
		return classes.findById(classId).filter(found -> mayOpen(user, found))
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	/** Only teachers may change tests, which the controller checks by role. */
	private static boolean mayOpen(CurrentUser user, TuitionClass tuitionClass) {
		return user.role() != Role.TEACHER || tuitionClass.getTeacher().getId() == user.id();
	}

	private Map<Long, AttemptCount> countAttempts(List<OnlineTest> found) {
		return found.isEmpty() ? Map.of() : attempts.countByTests(found.stream().map(OnlineTest::getId).toList())
				.stream().collect(Collectors.toMap(AttemptCount::getTestId, count -> count));
	}

	private TestDetailsResponse toDetails(OnlineTest test) {
		return new TestDetailsResponse(toResponse(test, countAttempts(List.of(test)).get(test.getId())),
				test.getQuestions().stream()
						.map(question -> new TestDetailsResponse.Question(question.getId(), question.getText(),
								question.getOptions(), question.getCorrectOption(), question.getMarks(),
								question.getExplanation()))
						.toList());
	}

	private TestResponse toResponse(OnlineTest test, AttemptCount count) {
		return new TestResponse(test.getId(), test.getVersion(), test.getTuitionClass().getId(),
				test.getTuitionClass().getName(), test.getTitle(), test.getOpensAt(), test.getClosesAt(),
				test.getMinutes(), stateOf(test), test.getQuestions().size(), test.totalMarks(),
				count == null ? 0 : count.getStarted(), count == null ? 0 : count.getSubmitted(),
				test.getExam() == null ? null : test.getExam().getId());
	}

	private State stateOf(OnlineTest test) {
		Instant now = clock.instant();
		if (test.getStatus() == TestStatus.DRAFT) {
			return State.DRAFT;
		}
		if (test.getExam() != null) {
			return State.MARKED;
		}
		if (now.isBefore(test.getOpensAt())) {
			return State.SCHEDULED;
		}
		return now.isBefore(test.getClosesAt()) ? State.OPEN : State.CLOSED;
	}
}
