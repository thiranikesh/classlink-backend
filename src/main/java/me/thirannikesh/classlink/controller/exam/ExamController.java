package me.thirannikesh.classlink.controller.exam;

import java.util.Locale;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.exam.ExamRequest;
import me.thirannikesh.classlink.dto.request.exam.MarkCorrectionRequest;
import me.thirannikesh.classlink.dto.request.exam.MarksRequest;
import me.thirannikesh.classlink.dto.request.exam.PublishRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.dto.response.exam.ExamMarksResponse;
import me.thirannikesh.classlink.dto.response.exam.ExamResponse;
import me.thirannikesh.classlink.dto.response.exam.ResultResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.exam.ExamService;
import me.thirannikesh.classlink.service.exam.ResultService;

/** Only teachers change exams and marks. The service checks that the class is theirs. */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class ExamController {

	private static final String VIEW = "hasAnyRole('OWNER', 'OFFICE', 'TEACHER')";

	private final ExamService service;
	private final ResultService results;

	@GetMapping("/classes/{classId}/exams")
	@PreAuthorize(VIEW)
	PageResponse<ExamResponse> findByClass(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@PageableDefault(size = 20) Pageable pageable) {
		return service.findByClass(user, classId, pageable);
	}

	@PostMapping("/classes/{classId}/exams")
	@ResponseStatus(HttpStatus.CREATED)
	ExamResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@Valid @RequestBody ExamRequest request) {
		return service.create(user, classId, request);
	}

	/** One student's published results in this class. */
	@GetMapping("/classes/{classId}/students/{studentId}/results")
	@PreAuthorize(VIEW)
	PageResponse<ResultResponse> results(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@PathVariable long studentId, @PageableDefault(size = 20) Pageable pageable) {
		return results.findInClass(user, classId, studentId, pageable);
	}

	@GetMapping("/exams/{id}")
	@PreAuthorize(VIEW)
	ExamMarksResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return service.get(user, id);
	}

	@PatchMapping("/exams/{id}")
	ExamResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody ExamRequest request) {
		return service.update(user, id, request);
	}

	@DeleteMapping("/exams/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		service.delete(user, id);
	}

	@PutMapping("/exams/{id}/marks")
	ExamMarksResponse saveMarks(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody MarksRequest request) {
		return service.saveMarks(user, id, request);
	}

	@PatchMapping("/exams/{id}/marks/{studentId}")
	ExamMarksResponse correct(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@PathVariable long studentId, @Valid @RequestBody MarkCorrectionRequest request) {
		return service.correct(user, id, studentId, request);
	}

	@PostMapping("/exams/{id}/publish")
	ExamMarksResponse publish(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody PublishRequest request) {
		return service.publish(user, id, request.version());
	}

	@PostMapping("/exams/{id}/publish/preview")
	NoticeResponse previewPublish(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody PublishRequest request, Locale locale) {
		return service.previewPublish(user, id, request.version(),
				"si".equals(locale.getLanguage()) ? Language.SI : Language.EN);
	}
}
