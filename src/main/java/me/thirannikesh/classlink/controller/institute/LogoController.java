package me.thirannikesh.classlink.controller.institute;

import java.io.IOException;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.institute.LogoService;

@RestController
@RequestMapping("/api/v1/settings/logo")
@RequiredArgsConstructor
public class LogoController {

	private final LogoService service;

	/** Open to every role of the institute, because the logo is also printed on receipts. */
	@GetMapping
	ResponseEntity<byte[]> get() {
		LogoService.Logo logo = service.get();
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(logo.contentType()))
				.cacheControl(CacheControl.noStore()).body(logo.content());
	}

	@PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize("hasRole('OWNER')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void replace(@RequestParam MultipartFile file) throws IOException {
		service.replace(file.getBytes());
	}

	@DeleteMapping
	@PreAuthorize("hasRole('OWNER')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove() {
		service.remove();
	}
}
