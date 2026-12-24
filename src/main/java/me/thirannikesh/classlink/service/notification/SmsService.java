package me.thirannikesh.classlink.service.notification;

import java.util.Map;

import me.thirannikesh.classlink.dto.response.notification.SmsUsageResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.notification.SmsEventType;

public interface SmsService {

	/**
	 * Saves a message to be sent later. Must be called inside the transaction that makes the change.
	 * Does nothing if this number has already been told about this event.
	 */
	void queue(SmsEventType type, String eventKey, String recipient, Long userId, Language language,
			Map<String, String> values);

	/** Sends waiting messages for every institute. Called by the scheduled job. */
	void sendWaiting();

	/** What the current institute has used of its monthly limit. */
	SmsUsageResponse usage();
}
