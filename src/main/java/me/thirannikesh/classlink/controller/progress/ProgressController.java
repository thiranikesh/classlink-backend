package me.thirannikesh.classlink.controller.progress;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.response.progress.ClassProgressResponse;
import me.thirannikesh.classlink.dto.response.progress.StudentProgressResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.progress.ProgressService;

/** For teachers. The service checks that the class is theirs. */
@RestController
@RequestMapping("/api/v1/classes/{classId}")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class ProgressController {

	private final ProgressService service;

	@GetMapping("/progress")
	ClassProgressResponse ofClass(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId) {
		return service.ofClass(user, classId);
	}

	@GetMapping("/students/{studentId}/progress")
	StudentProgressResponse ofStudent(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId,
			@PathVariable long studentId) {
		return service.ofStudent(user, classId, studentId);
	}
}
