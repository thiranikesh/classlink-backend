package me.thirannikesh.classlink.controller.institute;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.institute.SettingsRequest;
import me.thirannikesh.classlink.dto.response.institute.SettingsResponse;
import me.thirannikesh.classlink.service.institute.SettingsService;

@RestController
@RequestMapping("/api/v1/settings")
@RequiredArgsConstructor
public class SettingsController {

	private final SettingsService service;

	@GetMapping
	@PreAuthorize("hasAnyRole('OWNER', 'OFFICE')")
	SettingsResponse get() {
		return service.get();
	}

	@PutMapping
	@PreAuthorize("hasRole('OWNER')")
	SettingsResponse update(@Valid @RequestBody SettingsRequest request) {
		return service.update(request);
	}
}
