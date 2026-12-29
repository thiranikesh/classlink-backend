package me.thirannikesh.classlink.controller.classes;

import java.time.LocalDate;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.classes.ChildResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.classes.SessionService;

/** The user's own timetable (CLS-12). */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class TimetableController {

	private final SessionService service;

	/** Seven days. A parent also gives the child. */
	@GetMapping("/timetable")
	@PreAuthorize("hasAnyRole('TEACHER', 'STUDENT', 'PARENT')")
	List<SessionResponse> week(@AuthenticationPrincipal CurrentUser user, @RequestParam LocalDate from,
			@RequestParam(required = false) Long studentId) {
		return service.week(user, from, studentId);
	}

	@GetMapping("/children")
	@PreAuthorize("hasRole('PARENT')")
	List<ChildResponse> children(@AuthenticationPrincipal CurrentUser user) {
		return service.children(user);
	}
}
