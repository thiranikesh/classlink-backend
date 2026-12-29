package me.thirannikesh.classlink.controller.exam;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.exam.ResultResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.exam.ResultService;

/** The student's own published results. */
@RestController
@RequestMapping("/api/v1/me/results")
@PreAuthorize("hasAnyRole('STUDENT', 'PARENT')")
@RequiredArgsConstructor
public class ResultController {

	private final ResultService service;

	/** A parent also gives the child. */
	@GetMapping
	PageResponse<ResultResponse> find(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) Long studentId, @PageableDefault(size = 20) Pageable pageable) {
		return service.findOwn(user, studentId, pageable);
	}
}
