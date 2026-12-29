package me.thirannikesh.classlink.service.impl.exam;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.LocalDates;
import me.thirannikesh.classlink.dto.request.exam.ExamRequest;
import me.thirannikesh.classlink.dto.request.exam.MarkCorrectionRequest;
import me.thirannikesh.classlink.dto.request.exam.MarksRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.dto.response.exam.ExamMarksResponse;
import me.thirannikesh.classlink.dto.response.exam.ExamResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.audit.AuditAction;
import me.thirannikesh.classlink.entity.classes.TuitionClass;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.exam.ExamStatus;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.entity.student.Student;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.ConflictException;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.EnrolmentRepository;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.exam.ExamMarkRepository;
import me.thirannikesh.classlink.repository.exam.ExamRepository;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.onlinetest.OnlineTestRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.audit.AuditService;
import me.thirannikesh.classlink.service.exam.ExamService;

/** The exam's version guards its marks as well: every change of a mark also changes the exam. */
@Service
@RequiredArgsConstructor
public class ExamServiceImpl implements ExamService {

	private final ExamRepository exams;
	private final ExamMarkRepository marks;
	private final OnlineTestRepository tests;
	private final TuitionClassRepository classes;
	private final EnrolmentRepository enrolments;
	private final GradeBoundaryRepository grades;
	private final ExamNotices notices;
	private final AuditService audit;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<ExamResponse> findByClass(CurrentUser user, long classId, Pageable pageable) {
		findClass(user, classId);
		// Always newest first, whatever order the request asks for.
		return PageResponse.of(exams.findByTuitionClassIdOrderByExamDateDescIdDesc(classId,
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())), ExamResponse::of);
	}

	@Override
	@Transactional(readOnly = true)
	public ExamMarksResponse get(CurrentUser user, long id) {
		return toResponse(find(user, id));
	}

	@Override
	@Transactional
	public ExamResponse create(CurrentUser user, long classId, ExamRequest request) {
		Exam exam = new Exam();
		exam.setTuitionClass(findClass(user, classId));
		return save(exam, request);
	}

	@Override
	@Transactional
	public ExamResponse update(CurrentUser user, long id, ExamRequest request) {
		Exam exam = findDraftToChange(user, id);
		checkVersion(exam, request.version());
		boolean sameTest = exam.getTotalMarks() == request.totalMarks() && exam.getExamDate().equals(request.examDate());
		if (!sameTest && tests.existsByExam(exam)) {
			throw fromTest();
		}
		if (marks.existsAbove(id, BigDecimal.valueOf(request.totalMarks()))) {
			throw new BusinessRuleException("TOTAL_TOO_LOW", "A student already has more marks than this total");
		}
		return save(exam, request);
	}

	@Override
	@Transactional
	public void delete(CurrentUser user, long id) {
		Exam exam = findDraftToChange(user, id);
		if (tests.existsByExam(exam)) {
			throw fromTest();
		}
		marks.deleteAll(marks.findByExams(List.of(id)));
		marks.flush();
		exams.delete(exam);
	}

	private static ConflictException fromTest() {
		return new ConflictException("EXAM_FROM_TEST", "These marks come from an online test");
	}

	@Override
	@Transactional
	public ExamMarksResponse saveMarks(CurrentUser user, long id, MarksRequest request) {
		Exam exam = findDraftToChange(user, id);
		checkVersion(exam, request.version());
		refuseBeforeExamDay(exam);
		Map<Long, ExamMark> saved = marksOf(exam);
		Map<Long, Student> students = studentsOf(exam, saved);
		for (MarksRequest.Entry entry : request.marks()) {
			Student student = findIn(students, entry.studentId());
			ExamMark mark = saved.get(entry.studentId());
			if (entry.marks() == null && !entry.absent()) {
				if (mark != null) {
					marks.delete(mark);
					saved.remove(entry.studentId());
				}
				continue;
			}
			check(exam, entry.marks(), entry.absent());
			if (mark == null) {
				mark = new ExamMark(exam, student);
				saved.put(entry.studentId(), mark);
			}
			mark.setResult(entry.marks());
			marks.save(mark);
		}
		return saveChanged(exam);
	}

	@Override
	@Transactional
	public ExamMarksResponse publish(CurrentUser user, long id, long version) {
		Exam exam = findDraftToChange(user, id);
		checkVersion(exam, version);
		List<ExamMark> all = checkComplete(exam);
		notices.sendPublished(all);
		exam.setStatus(ExamStatus.PUBLISHED);
		exam.setPublishedAt(clock.instant());
		return saveChanged(exam);
	}

	@Override
	@Transactional(readOnly = true)
	public NoticeResponse previewPublish(CurrentUser user, long id, long version, Language language) {
		Exam exam = refusePublished(find(user, id));
		checkVersion(exam, version);
		return notices.previewPublished(checkComplete(exam), language);
	}

	@Override
	@Transactional
	public ExamMarksResponse correct(CurrentUser user, long id, long studentId, MarkCorrectionRequest request) {
		Exam exam = open(user, exams.findLocked(id));
		if (exam.getStatus() != ExamStatus.PUBLISHED) {
			throw new ConflictException("EXAM_NOT_PUBLISHED", "These marks are not published yet");
		}
		checkVersion(exam, request.version());
		check(exam, request.marks(), request.absent());
		if (request.marks() == null && !request.absent()) {
			throw new BusinessRuleException("MARK_NEEDED", "Enter the marks, or choose Absent");
		}
		Map<Long, ExamMark> saved = marksOf(exam);
		Student student = findIn(studentsOf(exam, saved), studentId);
		ExamMark mark = saved.get(studentId);
		Map<String, Object> before = mark == null ? null : auditValues(mark);
		if (mark == null) {
			mark = new ExamMark(exam, student);
		} else if (mark.isAbsent() == request.absent()
				&& (request.absent() || mark.getMarks().compareTo(request.marks()) == 0)) {
			throw new BusinessRuleException("MARK_UNCHANGED", "The student already has these marks");
		}
		mark.setResult(request.marks());
		marks.save(mark);
		audit.record(AuditAction.PUBLISHED_MARK_CHANGED, "exam_mark", mark.getId(), before, auditValues(mark),
				request.reason().trim());
		notices.sendCorrected(mark, request.version(), request.sendSms());
		return saveChanged(exam);
	}

	private ExamResponse save(Exam exam, ExamRequest request) {
		exam.setTitle(request.title().trim());
		exam.setExamDate(request.examDate());
		exam.setTotalMarks(request.totalMarks());
		return ExamResponse.of(exams.saveAndFlush(exam));
	}

	/** Raises the exam's version. Someone who saved from the same screen at the same moment gets an error. */
	private ExamMarksResponse saveChanged(Exam exam) {
		exam.setMarksSavedAt(clock.instant());
		return toResponse(exams.saveAndFlush(exam));
	}

	private Exam find(CurrentUser user, long id) {
		return open(user, exams.findById(id));
	}

	private static Exam open(CurrentUser user, Optional<Exam> found) {
		return found.filter(exam -> mayOpen(user, exam.getTuitionClass()))
				.orElseThrow(() -> new ResourceNotFoundException("EXAM_NOT_FOUND", "The exam was not found"));
	}

	private Exam findDraftToChange(CurrentUser user, long id) {
		return refusePublished(open(user, exams.findLocked(id)));
	}

	private static Exam refusePublished(Exam exam) {
		if (exam.getStatus() != ExamStatus.DRAFT) {
			throw new ConflictException("EXAM_PUBLISHED", "These marks are already published");
		}
		return exam;
	}

	private static void checkVersion(Exam exam, Long version) {
		if (!Objects.equals(exam.getVersion(), version)) {
			throw new ConflictException("RECORD_CHANGED", "Someone else changed this record. Reload it and try again");
		}
	}

	private TuitionClass findClass(CurrentUser user, long classId) {
		return classes.findById(classId).filter(found -> mayOpen(user, found))
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
	}

	/** Only teachers may change exams, which the controller checks by role. */
	private static boolean mayOpen(CurrentUser user, TuitionClass tuitionClass) {
		return user.role() != Role.TEACHER || tuitionClass.getTeacher().getId() == user.id();
	}

	private void refuseBeforeExamDay(Exam exam) {
		if (exam.getExamDate().isAfter(LocalDates.today(clock))) {
			throw new ConflictException("EXAM_NOT_HELD", "Marks can be entered from the day of the exam");
		}
	}

	private static void check(Exam exam, BigDecimal value, boolean absent) {
		if (value != null && (absent || value.signum() < 0
				|| value.compareTo(BigDecimal.valueOf(exam.getTotalMarks())) > 0)) {
			throw new BusinessRuleException("MARK_OUT_OF_RANGE", "Marks must be from 0 to the total of the exam");
		}
	}

	/** Every student needs marks or Absent before publishing (EXM-4). */
	private List<ExamMark> checkComplete(Exam exam) {
		refuseBeforeExamDay(exam);
		Map<Long, ExamMark> saved = marksOf(exam);
		int missing = studentsOf(exam, saved).size() - saved.size();
		if (missing > 0 || saved.isEmpty()) {
			throw new ConflictException("MARKS_MISSING", "Every student needs marks or Absent first");
		}
		return List.copyOf(saved.values());
	}

	private Map<Long, ExamMark> marksOf(Exam exam) {
		Map<Long, ExamMark> found = new LinkedHashMap<>();
		marks.findByExams(List.of(exam.getId())).forEach(mark -> found.put(mark.getStudent().getId(), mark));
		return found;
	}

	/** Everyone enrolled on the day of the exam, and anyone who has marks already. */
	private Map<Long, Student> studentsOf(Exam exam, Map<Long, ExamMark> saved) {
		Map<Long, Student> students = new HashMap<>();
		enrolments.findStudents(exam.getTuitionClass(), exam.getExamDate(), exam.getExamDate())
				.forEach(student -> students.put(student.getId(), student));
		saved.forEach((id, mark) -> students.putIfAbsent(id, mark.getStudent()));
		return students;
	}

	private static Student findIn(Map<Long, Student> students, Long studentId) {
		Student student = students.get(studentId);
		if (student == null) {
			throw new ResourceNotFoundException("STUDENT_NOT_FOUND", "The student was not found");
		}
		return student;
	}

	private ExamMarksResponse toResponse(Exam exam) {
		Map<Long, ExamMark> saved = marksOf(exam);
		ExamFigures figures = new ExamFigures(List.copyOf(saved.values()));
		List<GradeBoundary> boundaries = grades.findAllByOrderByMinPercentageDesc();
		List<ExamMarksResponse.Row> rows = new ArrayList<>();
		studentsOf(exam, saved).values().stream()
				.sorted(Comparator.comparing(Student::getFullName, String.CASE_INSENSITIVE_ORDER)
						.thenComparing(Student::getId))
				.forEach(student -> {
					ExamMark mark = saved.get(student.getId());
					BigDecimal value = mark == null ? null : mark.getMarks();
					rows.add(new ExamMarksResponse.Row(student.getId(), student.getStudentNo(), student.getFullName(),
							value, mark != null && mark.isAbsent(),
							ExamFigures.grade(value, exam.getTotalMarks(), boundaries),
							mark == null ? null : figures.rankOf(mark)));
				});
		return new ExamMarksResponse(ExamResponse.of(exam), figures.average(), figures.highest(), figures.lowest(),
				rows);
	}

	private static Map<String, Object> auditValues(ExamMark mark) {
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("student", mark.getStudent().getStudentNo() + " " + mark.getStudent().getFullName());
		values.put("class", mark.getExam().getTuitionClass().getName());
		values.put("exam", mark.getExam().getTitle());
		values.put("marks",
				mark.isAbsent() ? "ABSENT" : mark.getMarks().stripTrailingZeros().toPlainString());
		return values;
	}
}
