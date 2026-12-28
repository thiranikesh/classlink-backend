package me.thirannikesh.classlink.controller.classes;

import java.time.LocalDate;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import me.thirannikesh.classlink.dto.request.classes.ClassRequest;
import me.thirannikesh.classlink.dto.request.classes.EnrolmentEndRequest;
import me.thirannikesh.classlink.dto.request.classes.EnrolmentRequest;
import me.thirannikesh.classlink.dto.request.classes.SlotRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.ClassResponse;
import me.thirannikesh.classlink.dto.response.classes.EnrolmentResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.entity.classes.ClassStatus;
import me.thirannikesh.classlink.service.classes.ClassService;
import me.thirannikesh.classlink.service.classes.EnrolmentService;
import me.thirannikesh.classlink.service.classes.TimetableService;

@RestController
@RequestMapping("/api/v1/classes")
@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
@RequiredArgsConstructor
public class ClassController {

	private final ClassService service;
	private final TimetableService timetable;
	private final EnrolmentService enrolments;

	@GetMapping
	PageResponse<ClassResponse> search(@RequestParam(required = false) ClassStatus status,
			@RequestParam(required = false) Integer grade, @RequestParam(required = false) String search,
			@PageableDefault(size = 20, sort = "name") Pageable pageable) {
		return service.search(status, grade, search, pageable);
	}

	@GetMapping("/{id}")
	ClassResponse get(@PathVariable long id) {
		return service.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ClassResponse create(@Valid @RequestBody ClassRequest request) {
		return service.create(request);
	}

	@PatchMapping("/{id}")
	ClassResponse update(@PathVariable long id, @Valid @RequestBody ClassRequest request) {
		return service.update(id, request);
	}

	@PostMapping("/{id}/slots")
	@ResponseStatus(HttpStatus.CREATED)
	ClassResponse addSlot(@PathVariable long id, @Valid @RequestBody SlotRequest request) {
		timetable.addSlot(id, request);
		return service.get(id);
	}

	@PutMapping("/{id}/slots/{slotId}")
	ClassResponse changeSlot(@PathVariable long id, @PathVariable long slotId,
			@Valid @RequestBody SlotRequest request) {
		timetable.changeSlot(id, slotId, request);
		return service.get(id);
	}

	@DeleteMapping("/{id}/slots/{slotId}")
	ClassResponse endSlot(@PathVariable long id, @PathVariable long slotId, @RequestParam LocalDate from) {
		timetable.endSlot(id, slotId, from);
		return service.get(id);
	}

	@GetMapping("/{id}/sessions")
	PageResponse<SessionResponse> upcoming(@PathVariable long id,
			@PageableDefault(size = 20, sort = "startsAt") Pageable pageable) {
		return timetable.upcoming(id, pageable);
	}

	@GetMapping("/{id}/enrolments")
	PageResponse<EnrolmentResponse> enrolments(@PathVariable long id, @RequestParam(defaultValue = "false") boolean ended,
			@PageableDefault(size = 20, sort = "student.fullName") Pageable pageable) {
		return enrolments.findByClass(id, ended, pageable);
	}

	@PostMapping("/{id}/enrolments")
	@ResponseStatus(HttpStatus.CREATED)
	EnrolmentResponse enrol(@PathVariable long id, @Valid @RequestBody EnrolmentRequest request) {
		return enrolments.enrol(id, request);
	}

	@PostMapping("/{id}/enrolments/{enrolmentId}/end")
	EnrolmentResponse endEnrolment(@PathVariable long id, @PathVariable long enrolmentId,
			@Valid @RequestBody EnrolmentEndRequest request) {
		return enrolments.end(id, enrolmentId, request.endDate());
	}
}
