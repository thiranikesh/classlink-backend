package me.thirannikesh.classlink.service.impl.exam;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.exam.ResultResponse;
import me.thirannikesh.classlink.dto.response.exam.ResultResponse.Place;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.exam.Exam;
import me.thirannikesh.classlink.entity.exam.ExamMark;
import me.thirannikesh.classlink.entity.institute.GradeBoundary;
import me.thirannikesh.classlink.exception.ResourceNotFoundException;
import me.thirannikesh.classlink.repository.classes.TuitionClassRepository;
import me.thirannikesh.classlink.repository.exam.ExamMarkRepository;
import me.thirannikesh.classlink.repository.institute.GradeBoundaryRepository;
import me.thirannikesh.classlink.repository.institute.InstituteSettingRepository;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.exam.ResultService;
import me.thirannikesh.classlink.service.impl.student.OwnStudents;

@Service
@RequiredArgsConstructor
public class ResultServiceImpl implements ResultService {

	private static final int PLACES = 3;
	private static final int MIN_FOR_AVERAGE = 3;

	private final ExamMarkRepository marks;
	private final TuitionClassRepository classes;
	private final GradeBoundaryRepository grades;
	private final InstituteSettingRepository settings;
	private final OwnStudents ownStudents;

	/** Who is looking. The students are the viewer and their children, whose marks they know already. */
	private record Viewer(boolean staff, boolean showRank, Set<Long> students) {
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<ResultResponse> findOwn(CurrentUser user, Long studentId, Pageable pageable) {
		boolean showRank = settings.findCurrent().orElseThrow().isShowRank();
		return find(ownStudents.find(user, studentId).getId(), null,
				new Viewer(false, showRank, ownStudents.findIds(user)), pageable);
	}

	@Override
	@Transactional(readOnly = true)
	public PageResponse<ResultResponse> findInClass(CurrentUser user, long classId, long studentId,
			Pageable pageable) {
		classes.findById(classId)
				.filter(found -> user.role() != Role.TEACHER || found.getTeacher().getId() == user.id())
				.orElseThrow(() -> new ResourceNotFoundException("CLASS_NOT_FOUND", "The class was not found"));
		return find(studentId, classId, new Viewer(true, true, Set.of()), pageable);
	}

	private PageResponse<ResultResponse> find(long studentId, Long classId, Viewer viewer, Pageable pageable) {
		Page<ExamMark> found = marks.findPublished(studentId, classId,
				PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
		List<Long> examIds = found.stream().map(mark -> mark.getExam().getId()).toList();
		Map<Long, List<ExamMark>> byExam = examIds.isEmpty() ? Map.of() : marks.findByExams(examIds).stream()
				.collect(Collectors.groupingBy(mark -> mark.getExam().getId()));
		List<GradeBoundary> boundaries = grades.findAllByOrderByMinPercentageDesc();
		return PageResponse.of(found, mark -> toResponse(mark, new ExamFigures(byExam.get(mark.getExam().getId())),
				boundaries, viewer));
	}

	private static ResultResponse toResponse(ExamMark own, ExamFigures figures, List<GradeBoundary> boundaries,
			Viewer viewer) {
		Exam exam = own.getExam();
		int ranked = figures.ranked().size();
		List<Place> places = viewer.showRank() ? figures.ranked().stream().filter(mark -> figures.rankOf(mark) <= PLACES)
				.map(mark -> new Place(figures.rankOf(mark), mark.getStudent().getFullName(), mark.getMarks(),
						Objects.equals(mark.getId(), own.getId())))
				.toList() : List.of();
		return new ResultResponse(exam.getId(), exam.getTuitionClass().getId(), exam.getTuitionClass().getName(),
				exam.getTitle(), exam.getExamDate(), exam.getTotalMarks(), own.getMarks(), own.isAbsent(),
				ExamFigures.grade(own.getMarks(), exam.getTotalMarks(), boundaries),
				maySeeAverage(viewer, figures) ? figures.average() : null,
				viewer.showRank() ? figures.rankOf(own) : null, viewer.showRank() ? ranked : null, places);
	}

	/** When only one mark is unknown to the viewer, the average would give it away (EXM-6). */
	private static boolean maySeeAverage(Viewer viewer, ExamFigures figures) {
		long unknown = figures.ranked().stream()
				.filter(mark -> !viewer.students().contains(mark.getStudent().getId()))
				.filter(mark -> !viewer.showRank() || figures.rankOf(mark) > PLACES).count();
		return viewer.staff() || figures.ranked().size() >= MIN_FOR_AVERAGE && unknown != 1;
	}
}
