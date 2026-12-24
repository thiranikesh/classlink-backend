package me.thirannikesh.classlink.controller.account;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import me.thirannikesh.classlink.dto.request.account.LanguageRequest;
import me.thirannikesh.classlink.dto.request.account.StaffRequest;
import me.thirannikesh.classlink.dto.request.account.StaffUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.account.StaffResponse;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.account.StaffService;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StaffController {

	private final StaffService service;

	@GetMapping("/staff")
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
	PageResponse<StaffResponse> search(@RequestParam(required = false) Role role,
			@RequestParam(required = false) String search,
			@PageableDefault(size = 20, sort = "fullName") Pageable pageable) {
		return service.search(role, search, pageable);
	}

	@PostMapping("/staff")
	@PreAuthorize("hasRole('OWNER')")
	@ResponseStatus(HttpStatus.CREATED)
	StaffResponse create(@Valid @RequestBody StaffRequest request) {
		return service.create(request);
	}

	@PatchMapping("/staff/{id}")
	@PreAuthorize("hasRole('OWNER')")
	StaffResponse update(@PathVariable long id, @Valid @RequestBody StaffUpdateRequest request) {
		return service.update(id, request);
	}

	@PutMapping("/me/language")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void changeLanguage(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody LanguageRequest request) {
		service.changeLanguage(user.id(), request.language());
	}
}
