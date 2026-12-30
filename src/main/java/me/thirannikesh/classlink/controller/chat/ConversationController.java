package me.thirannikesh.classlink.controller.chat;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.dto.request.chat.ConversationRequest;
import me.thirannikesh.classlink.dto.request.chat.MessageRequest;
import me.thirannikesh.classlink.dto.request.chat.ReadRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.chat.ContactResponse;
import me.thirannikesh.classlink.dto.response.chat.ConversationResponse;
import me.thirannikesh.classlink.dto.response.chat.MessagesResponse;
import me.thirannikesh.classlink.dto.response.chat.SentResponse;
import me.thirannikesh.classlink.dto.response.chat.UnreadResponse;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.service.chat.ConversationService;

/** The service checks that the conversation belongs to the parent or teacher. Office staff and students have no access. */
@RestController
@RequestMapping("/api/v1/conversations")
@PreAuthorize("hasAnyRole('PARENT', 'TEACHER')")
@RequiredArgsConstructor
public class ConversationController {

	private static final String VIEW = "hasAnyRole('PARENT', 'TEACHER', 'OWNER')";

	private final ConversationService service;

	@GetMapping
	@PreAuthorize(VIEW)
	PageResponse<ConversationResponse> find(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) String search, @PageableDefault(size = 20) Pageable pageable) {
		return service.find(user, search, pageable);
	}

	@GetMapping("/contacts")
	List<ContactResponse> findContacts(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) Long classId, @RequestParam(required = false) Long studentId) {
		return service.findContacts(user, classId, studentId);
	}

	@GetMapping("/unread")
	UnreadResponse countUnread(@AuthenticationPrincipal CurrentUser user) {
		return new UnreadResponse(service.countUnread(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	SentResponse start(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ConversationRequest request) {
		return service.start(user, request);
	}

	/** Each request of an owner is recorded in the change history. */
	@GetMapping("/{id}/messages")
	@PreAuthorize(VIEW)
	MessagesResponse read(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@RequestParam(required = false) Long before) {
		return service.read(user, id, before);
	}

	@PostMapping("/{id}/messages")
	@ResponseStatus(HttpStatus.CREATED)
	SentResponse send(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody MessageRequest request) {
		return service.send(user, id, request.text());
	}

	@PostMapping("/{id}/read")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void markRead(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
			@Valid @RequestBody ReadRequest request) {
		service.markRead(user, id, request.messageId());
	}
}
