package me.thirannikesh.classlink.controller.onlinetest;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.onlinetest.AnswerRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.StudentTestResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestPaperResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestReviewResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.onlinetest.StudentTestService;

/** Students take tests here. Nothing here gives the correct answers before the marks are published. */
@RestController
@RequestMapping("/api/v1/me/tests")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentTestController {

	private final StudentTestService service;

	@GetMapping
	PageResponse<StudentTestResponse> find(@AuthenticationPrincipal CurrentUser user,
			@PageableDefault(size = 20) Pageable pageable) {
		return service.find(user, pageable);
	}

	@PostMapping("/{id}/start")
	TestPaperResponse start(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return service.start(user, id);
	}

	@PutMapping("/{id}/answers/{questionId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void answer(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @PathVariable long questionId,
			@Valid @RequestBody AnswerRequest request) {
		service.answer(user, id, questionId, request.choice());
	}

	@PostMapping("/{id}/submit")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void submit(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		service.submit(user, id);
	}

	@GetMapping("/{id}/review")
	TestReviewResponse review(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return service.review(user, id);
	}
}
