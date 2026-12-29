package me.thirannikesh.classlink.controller.onlinetest;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import me.thirannikesh.classlink.dto.request.onlinetest.AiQuestionsRequest;
import me.thirannikesh.classlink.dto.request.onlinetest.TestClosingRequest;
import me.thirannikesh.classlink.dto.request.onlinetest.TestRequest;
import me.thirannikesh.classlink.dto.request.onlinetest.TestVersionRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.AiQuestionsResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestDetailsResponse;
import me.thirannikesh.classlink.dto.response.onlinetest.TestResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.onlinetest.AiQuestionService;
import me.thirannikesh.classlink.service.onlinetest.OnlineTestService;

/** Only teachers change tests. The service checks that the class is theirs. */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class OnlineTestController {

	private static final String VIEW = "hasAnyRole('OWNER', 'OFFICE', 'TEACHER')";

	private final OnlineTestService service;
	private final AiQuestionService aiQuestions;

	@GetMapping("/classes/{classId}/tests")
	@PreAuthorize(VIEW)
	PageResponse<TestResponse> findByClass(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@PageableDefault(size = 20) Pageable pageable) {
		return service.findByClass(user, classId, pageable);
	}

	@PostMapping("/classes/{classId}/tests")
	@ResponseStatus(HttpStatus.CREATED)
	TestDetailsResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@Valid @RequestBody TestRequest request) {
		return service.create(user, classId, request);
	}

	@GetMapping("/tests/{id}")
	@PreAuthorize(VIEW)
	TestDetailsResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return service.get(user, id);
	}

	@PutMapping("/tests/{id}")
	TestDetailsResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody TestRequest request) {
		return service.update(user, id, request);
	}

	@DeleteMapping("/tests/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		service.delete(user, id);
	}

	/** Only suggests questions. The teacher's page adds them to the test with an ordinary change. */
	@PostMapping("/tests/{id}/ai-questions")
	AiQuestionsResponse suggestQuestions(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody AiQuestionsRequest request) {
		return aiQuestions.suggest(user, id, request);
	}

	@PostMapping("/tests/{id}/open")
	TestDetailsResponse open(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody TestVersionRequest request) {
		return service.open(user, id, request.version());
	}

	@PostMapping("/tests/{id}/take-back")
	TestDetailsResponse takeBack(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody TestVersionRequest request) {
		return service.takeBack(user, id, request.version());
	}

	@PostMapping("/tests/{id}/closing")
	TestDetailsResponse changeClosing(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody TestClosingRequest request) {
		return service.changeClosing(user, id, request);
	}
}
