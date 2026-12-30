package me.thirannikesh.classlink.controller.ai;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.ai.AskRequest;
import me.thirannikesh.classlink.dto.request.ai.CorrectionRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.ai.AllowanceResponse;
import me.thirannikesh.classlink.dto.response.ai.ClassQuestionResponse;
import me.thirannikesh.classlink.dto.response.ai.OwnQuestionResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.ai.StudentQuestionService;

/** The service checks that the class or question belongs to the user. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StudentQuestionController {

	private final StudentQuestionService service;

	@GetMapping("/me/questions/allowance")
	@PreAuthorize("hasRole('STUDENT')")
	AllowanceResponse allowance(@AuthenticationPrincipal CurrentUser user) {
		return service.allowance(user);
	}

	@GetMapping("/me/questions")
	@PreAuthorize("hasRole('STUDENT')")
	PageResponse<OwnQuestionResponse> findOwn(@AuthenticationPrincipal CurrentUser user, @RequestParam long classId,
			@PageableDefault(size = 10) Pageable pageable) {
		return service.findOwn(user, classId, pageable);
	}

	@PostMapping("/me/questions")
	@PreAuthorize("hasRole('STUDENT')")
	@ResponseStatus(HttpStatus.CREATED)
	OwnQuestionResponse ask(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody AskRequest request) {
		return service.ask(user, request);
	}

	@PostMapping("/me/questions/{id}/report")
	@PreAuthorize("hasRole('STUDENT')")
	OwnQuestionResponse report(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return service.report(user, id);
	}

	@GetMapping("/classes/{classId}/questions")
	@PreAuthorize("hasRole('TEACHER')")
	PageResponse<ClassQuestionResponse> findByClass(@AuthenticationPrincipal CurrentUser user,
			@PathVariable long classId, @RequestParam(required = false) Long studentId,
			@PageableDefault(size = 10) Pageable pageable) {
		return service.findByClass(user, classId, studentId, pageable);
	}

	@PutMapping("/questions/{id}/correction")
	@PreAuthorize("hasRole('TEACHER')")
	ClassQuestionResponse correct(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody CorrectionRequest request) {
		return service.correct(user, id, request);
	}
}
