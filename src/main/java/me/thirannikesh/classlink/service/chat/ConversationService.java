package me.thirannikesh.classlink.service.chat;

import java.util.List;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.request.chat.ConversationRequest;
import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.chat.ContactResponse;
import me.thirannikesh.classlink.dto.response.chat.ConversationResponse;
import me.thirannikesh.classlink.dto.response.chat.MessagesResponse;
import me.thirannikesh.classlink.dto.response.chat.SentResponse;
import me.thirannikesh.classlink.security.CurrentUser;

/** Messages between parents and teachers. The owner may read them, which is recorded, but never writes. */
public interface ConversationService {

	/** A parent gets the teachers of all their children. A teacher gives a class and a student, and gets the parents. */
	List<ContactResponse> findContacts(CurrentUser user, Long classId, Long studentId);

	PageResponse<ConversationResponse> find(CurrentUser user, String search, Pageable pageable);

	long countUnread(CurrentUser user);

	/** Sends the first message, or adds to the conversation when there is one already. */
	SentResponse start(CurrentUser user, ConversationRequest request);

	SentResponse send(CurrentUser user, long id, String text);

	/** The newest messages, or those before the given one. */
	MessagesResponse read(CurrentUser user, long id, Long before);

	/** The user has seen everything up to this message. */
	void markRead(CurrentUser user, long id, long messageId);
}
