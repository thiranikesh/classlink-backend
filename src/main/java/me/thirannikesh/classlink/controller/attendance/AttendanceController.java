package me.thirannikesh.classlink.controller.attendance;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.attendance.TapRequest;
import me.thirannikesh.classlink.dto.response.attendance.AttendanceResponse;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.attendance.AttendanceService;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AttendanceController {

	private final AttendanceService service;

	/** Always answers 200, because the door page shows every result in the same place. */
	@PostMapping("/door/taps")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
	TapResponse tap(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody TapRequest request) {
		return service.tap(user, request);
	}

	@GetMapping("/sessions/{id}/attendance")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE', 'TEACHER')")
	AttendanceResponse list(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		return service.list(user, id);
	}
}
