package me.thirannikesh.classlink.controller.classes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.classes.MaterialCreateRequest;
import me.thirannikesh.classlink.dto.request.classes.MaterialUpdateRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.classes.MaterialResponse;
import me.thirannikesh.classlink.dto.response.classes.MyClassResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.classes.MaterialService;

/** Class materials (CLS-11). The service checks that a class belongs to the teacher or student. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MaterialController {

	private static final String MANAGE = "hasAnyRole('OWNER', 'TEACHER')";
	private static final String VIEW = "hasAnyRole('OWNER', 'OFFICE', 'TEACHER', 'STUDENT')";

	private final MaterialService service;

	@GetMapping("/me/classes")
	@PreAuthorize("hasAnyRole('TEACHER', 'STUDENT')")
	List<MyClassResponse> myClasses(@AuthenticationPrincipal CurrentUser user) {
		return service.findMyClasses(user);
	}

	@GetMapping("/classes/{classId}/materials")
	@PreAuthorize(VIEW)
	PageResponse<MaterialResponse> findByClass(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@PageableDefault(size = 20) Pageable pageable) {
		return service.findByClass(user, classId, pageable);
	}

	@PostMapping(path = "/classes/{classId}/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@PreAuthorize(MANAGE)
	@ResponseStatus(HttpStatus.CREATED)
	MaterialResponse create(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@Valid @ModelAttribute MaterialCreateRequest request, @RequestParam(required = false) MultipartFile file)
			throws IOException {
		MaterialService.Upload upload = file == null ? null
				: new MaterialService.Upload(file.getOriginalFilename(), file.getBytes());
		return service.create(user, classId, request, upload);
	}

	@PatchMapping("/materials/{id}")
	@PreAuthorize(MANAGE)
	MaterialResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody MaterialUpdateRequest request) {
		return service.update(user, id, request);
	}

	@DeleteMapping("/materials/{id}")
	@PreAuthorize(MANAGE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		service.delete(user, id);
	}

	/** Always sent as a download, so an uploaded file never runs as a page of this site. */
	@GetMapping("/materials/{id}/file")
	@PreAuthorize(VIEW)
	ResponseEntity<byte[]> download(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
		MaterialService.Download file = service.download(user, id);
		String disposition = ContentDisposition.attachment().filename(file.name(), StandardCharsets.UTF_8).build()
				.toString();
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition).cacheControl(CacheControl.noStore())
				.body(file.content());
	}
}
