package me.thirannikesh.classlink.controller.student;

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
import me.thirannikesh.classlink.dto.request.student.CardRequest;
import me.thirannikesh.classlink.dto.request.student.StudentRequest;
import me.thirannikesh.classlink.dto.request.student.StudentUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.student.ParentResponse;
import me.thirannikesh.classlink.dto.response.student.StudentResponse;
import me.thirannikesh.classlink.entity.student.StudentStatus;
import me.thirannikesh.classlink.service.student.StudentService;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
@RequiredArgsConstructor
public class StudentController {

	private final StudentService service;

	@GetMapping("/students")
	PageResponse<StudentResponse> search(@RequestParam(required = false) StudentStatus status,
			@RequestParam(required = false) Integer grade, @RequestParam(required = false) Long classId,
			@RequestParam(required = false) String search,
			@PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
		return service.search(status, grade, classId, search, pageable);
	}

	@GetMapping("/students/{id}")
	StudentResponse get(@PathVariable long id) {
		return service.get(id);
	}

	@PostMapping("/students")
	@ResponseStatus(HttpStatus.CREATED)
	StudentResponse create(@Valid @RequestBody StudentRequest request) {
		return service.create(request);
	}

	@PatchMapping("/students/{id}")
	StudentResponse update(@PathVariable long id, @Valid @RequestBody StudentUpdateRequest request) {
		return service.update(id, request);
	}

	/** Also replaces a lost card, which stops working at once. */
	@PutMapping("/students/{id}/card")
	StudentResponse giveCard(@PathVariable long id, @Valid @RequestBody CardRequest request) {
		return service.giveCard(id, request);
	}

	@DeleteMapping("/students/{id}/card")
	StudentResponse removeCard(@PathVariable long id) {
		return service.removeCard(id);
	}

	@GetMapping("/parents")
	ParentResponse findParent(@RequestParam String mobile) {
		return service.findParent(mobile);
	}
}
