package me.thirannikesh.classlink.controller.attendance;

import java.util.List;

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
import me.thirannikesh.classlink.dto.request.attendance.AttendanceReasonRequest;
import me.thirannikesh.classlink.dto.request.attendance.TapRequest;
import me.thirannikesh.classlink.dto.response.attendance.AttendanceResponse;
import me.thirannikesh.classlink.dto.response.attendance.TapResponse;
import me.thirannikesh.classlink.dto.response.attendance.UnmarkedClassResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.attendance.AbsenceService;
import me.thirannikesh.classlink.service.attendance.AttendanceService;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AttendanceController {

	private final AttendanceService service;
	private final AbsenceService absences;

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

	@PutMapping("/sessions/{id}/students/{studentId}/excuse")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE', 'TEACHER')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void excuse(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @PathVariable long studentId,
			@Valid @RequestBody AttendanceReasonRequest request) {
		absences.excuse(user, id, studentId, request.reason().trim());
	}

	@DeleteMapping("/sessions/{id}/students/{studentId}/excuse")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE', 'TEACHER')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void removeExcuse(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @PathVariable long studentId,
			@Valid @RequestBody AttendanceReasonRequest request) {
		absences.removeExcuse(user, id, studentId, request.reason().trim());
	}

	@GetMapping("/door/unmarked-classes")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
	List<UnmarkedClassResponse> unmarked() {
		return absences.findUnmarked();
	}

	/** Lets a locked student in for today. */
	@PostMapping("/students/{id}/door-pass")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void letIn(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody AttendanceReasonRequest request) {
		service.letIn(user, id, request.reason().trim());
	}
}
