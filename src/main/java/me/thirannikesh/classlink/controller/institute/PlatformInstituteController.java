package me.thirannikesh.classlink.controller.institute;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.institute.LimitsRequest;
import me.thirannikesh.classlink.dto.request.institute.ReasonRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.institute.InstituteResponse;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.service.institute.PlatformInstituteService;

/** SecurityConfig limits everything under /platform to platform admins. */
@RestController
@RequestMapping("/api/v1/platform/institutes")
@RequiredArgsConstructor
public class PlatformInstituteController {

	private final PlatformInstituteService service;

	@GetMapping
	PageResponse<InstituteResponse> search(@RequestParam(required = false) InstituteStatus status,
			@RequestParam(required = false) String search,
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
		return service.search(status, search, pageable);
	}

	@GetMapping("/{id}")
	InstituteResponse get(@PathVariable long id) {
		return service.get(id);
	}

	@PostMapping("/{id}/approve")
	InstituteResponse approve(@PathVariable long id) {
		return service.approve(id);
	}

	@PostMapping("/{id}/reject")
	InstituteResponse reject(@PathVariable long id, @Valid @RequestBody ReasonRequest request) {
		return service.reject(id, request.reason());
	}

	@PostMapping("/{id}/suspend")
	InstituteResponse suspend(@PathVariable long id, @Valid @RequestBody ReasonRequest request) {
		return service.suspend(id, request.reason());
	}

	@PostMapping("/{id}/reactivate")
	InstituteResponse reactivate(@PathVariable long id) {
		return service.reactivate(id);
	}

	@PutMapping("/{id}/limits")
	InstituteResponse changeLimits(@PathVariable long id, @Valid @RequestBody LimitsRequest request) {
		return service.changeLimits(id, request);
	}
}
