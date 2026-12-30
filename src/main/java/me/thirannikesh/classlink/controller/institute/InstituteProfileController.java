package me.thirannikesh.classlink.controller.institute;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.institute.InstituteProfileResponse;
import me.thirannikesh.classlink.service.institute.LogoService;

/** Needs no login: the login page shows whose page it is. */
@RestController
@RequestMapping("/api/v1/public/institutes/{code}")
@RequiredArgsConstructor
public class InstituteProfileController {

	private final LogoService service;

	@GetMapping
	InstituteProfileResponse get(@PathVariable String code) {
		return service.getProfile(code);
	}

	@GetMapping("/logo")
	ResponseEntity<byte[]> logo(@PathVariable String code) {
		LogoService.Logo logo = service.getPublic(code);
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(logo.contentType()))
				.cacheControl(CacheControl.maxAge(Duration.ofMinutes(5))).body(logo.content());
	}
}
