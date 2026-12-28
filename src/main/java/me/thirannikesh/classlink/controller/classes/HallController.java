package me.thirannikesh.classlink.controller.classes;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.classes.HallRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.HallResponse;
import me.thirannikesh.classlink.service.classes.HallService;

@RestController
@RequestMapping("/api/v1/halls")
@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
@RequiredArgsConstructor
public class HallController {

	private final HallService service;

	/** Teachers choose a hall when they move a class. */
	@GetMapping
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE', 'TEACHER')")
	PageResponse<HallResponse> findAll(@PageableDefault(size = 20, sort = "name") Pageable pageable) {
		return service.findAll(pageable);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	HallResponse create(@Valid @RequestBody HallRequest request) {
		return service.create(request);
	}

	@PatchMapping("/{id}")
	HallResponse update(@PathVariable long id, @Valid @RequestBody HallRequest request) {
		return service.update(id, request);
	}
}
