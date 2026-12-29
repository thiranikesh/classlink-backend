package me.thirannikesh.classlink.controller.classes;

import java.util.Locale;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.classes.SessionCancelRequest;
import me.thirannikesh.classlink.dto.request.classes.SessionMoveRequest;
import me.thirannikesh.classlink.dto.response.classes.NoticeResponse;
import me.thirannikesh.classlink.dto.response.classes.SessionResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.classes.SessionService;

/** Teachers may change only their own classes. The service checks that. */
@RestController
@RequestMapping("/api/v1/sessions/{id}")
@PreAuthorize("hasAnyRole('OWNER', 'OFFICE', 'TEACHER')")
@RequiredArgsConstructor
public class SessionController {

	private final SessionService service;

	@PostMapping("/cancel")
	SessionResponse cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody SessionCancelRequest request) {
		return service.cancel(user, id, request);
	}

	@PostMapping("/cancel/preview")
	NoticeResponse previewCancel(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody SessionCancelRequest request, Locale locale) {
		return service.previewCancel(user, id, request, languageOf(locale));
	}

	@PostMapping("/move")
	SessionResponse move(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody SessionMoveRequest request) {
		return service.move(user, id, request);
	}

	@PostMapping("/move/preview")
	NoticeResponse previewMove(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody SessionMoveRequest request, Locale locale) {
		return service.previewMove(user, id, request, languageOf(locale));
	}

	private static Language languageOf(Locale locale) {
		return "si".equals(locale.getLanguage()) ? Language.SI : Language.EN;
	}
}
