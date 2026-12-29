package me.thirannikesh.classlink.service.impl.progress;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.response.onlinetest.TestReviewResponse.Question;
import me.thirannikesh.classlink.dto.response.progress.ClassProgressResponse;
import me.thirannikesh.classlink.dto.response.progress.ClassProgressResponse.ExamPoint;
import me.thirannikesh.classlink.dto.response.progress.ProgressRow;
import me.thirannikesh.classlink.dto.response.progress.StudentProgressResponse;
import me.thirannikesh.classlink.dto.response.progress.StudentProgressResponse.TestMistakes;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.onlinetest.OnlineTest;
import me.thirannikesh.classlink.entity.onlinetest.TestAnswer;
import me.thirannikesh.classlink.entity.onlinetest.TestAttempt;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.ai.StudentQuestionRepository;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.exam.ExamMarkRepository;
import me.thirannikesh.classlink.repository.onlinetest.TestAttemptRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.progress.ProgressService;

/** Marks from other classes of a student are never used or mentioned, because they belong to another teacher. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgressServiceImpl implements ProgressService {

	private static final int TESTS_WITH_MISTAKES = 5;

	private final TuitionClassRepository classes;
	private final EnrolmentRepository enrolments;
	private final ExamMarkRepository marks;
	private final TestAttemptRepository attempts;
	private final StudentQuestionRepository questions;
	private final Clock clock;

	@Override
	public ClassProgressResponse ofClass(CurrentUser user, long classId) {
		TuitionClass tuitionClass = findClass(user, classId);
		LocalDate today = LocalDates.today(clock);
		List<ExamMark> all = marks.findPublishedByClass(classId);
		Map<Long, List<ExamMark>> byStudent = all.stream()
				.collect(Collectors.groupingBy(mark -> mark.getStudent().getId()));
		List<ProgressRow> rows = enrolments.findStudents(tuitionClass, today, today).stream()
				.map(student -> ProgressFigures.row(student, byStudent.getOrDefault(student.getId(), List.of())))
				.sorted(Comparator.comparing((ProgressRow row) -> row.reasons().isEmpty())
						.thenComparing(ProgressRow::fullName, String.CASE_INSENSITIVE_ORDER)
						.thenComparing(ProgressRow::studentId))
				.toList();
		List<ExamPoint> exams = toExams(all);
		long taken = rows.stream().mapToInt(ProgressRow::taken).sum();
		long expected = taken + rows.stream().mapToInt(ProgressRow::missed).sum();
		return new ClassProgressResponse(
				ProgressFigures.average(exams.stream().map(ExamPoint::average).filter(Objects::nonNull).toList()),
				expected == 0 ? null : ProgressFigures.percentage(BigDecimal.valueOf(taken), expected),
				(int) rows.stream().filter(row -> !row.reasons().isEmpty()).count(), exams, rows);
	}

	@Override
	public StudentProgressResponse ofStudent(CurrentUser user, long classId, long studentId) {
		TuitionClass tuitionClass = findClass(user, classId);
		Student student = enrolments.findStudentOf(classId, studentId, LocalDates.today(clock))
				.orElseThrow(() -> new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found"));
		List<TestMistakes> tests = attempts.findPublished(student, tuitionClass, Limit.of(TESTS_WITH_MISTAKES)).stream()
				.map(ProgressServiceImpl::toMistakes).toList();
		return new StudentProgressResponse(classId, tuitionClass.getName(),
				ProgressFigures.row(student, marks.findPublishedOfStudent(classId, studentId)), tests,
				questions.countByTuitionClassIdAndStudentId(classId, studentId));
	}

	private TuitionClass findClass(CurrentUser user, long classId) {
		return classes.findById(classId).filter(found -> found.getTeacher().getId() == user.id())
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	private static List<ExamPoint> toExams(List<ExamMark> all) {
		Map<Long, List<ExamMark>> byExam = all.stream().collect(
				Collectors.groupingBy(mark -> mark.getExam().getId(), LinkedHashMap::new, Collectors.toList()));
		return byExam.values().stream().map(found -> {
			Exam exam = found.get(0).getExam();
			return new ExamPoint(exam.getId(), exam.getTitle(), exam.getExamDate(),
					ProgressFigures.average(ProgressFigures.percentages(found)));
		}).toList();
	}

	private static TestMistakes toMistakes(TestAttempt attempt) {
		OnlineTest test = attempt.getTest();
		Map<Long, Integer> choices = attempt.getAnswers().stream()
				.collect(Collectors.toMap(answer -> answer.getQuestion().getId(), TestAnswer::getChoice));
		List<Question> wrong = test.getQuestions().stream()
				.filter(question -> !Objects.equals(choices.get(question.getId()), question.getCorrectOption()))
				.map(question -> new Question(question.getId(), question.getText(), question.getOptions(),
						question.getMarks(), choices.get(question.getId()), question.getCorrectOption(),
						question.getExplanation()))
				.toList();
		return new TestMistakes(test.getId(), test.getTitle(), test.getExam().getExamDate(), test.getQuestions().size(),
				wrong);
	}
}
