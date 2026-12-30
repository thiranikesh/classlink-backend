package me.thirannikesh.classlink.service.notification;

import java.util.Map;
import java.util.function.Function;

import org.springframework.data.domain.Pageable;

import me.thirannikesh.classlink.dto.response.PageResponse;
import me.thirannikesh.classlink.dto.response.notification.SmsMessageResponse;
import me.thirannikesh.classlink.dto.response.notification.SmsUsageResponse;
import me.thirannikesh.classlink.entity.account.Language;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.notification.SmsStatus;

public interface SmsService {

	/**
	 * Saves a message to be sent later. Must be called inside the transaction that makes the change.
	 * Does nothing if this number has already been told about this event.
	 */
	void queue(SmsEventType type, String eventKey, String recipient, Long userId, Language language,
			Map<String, String> values);

	/**
	 * Rewrites messages to this number that are not sent yet, found by the start of their event key.
	 * Must be called inside the transaction that makes the change. False when none was waiting.
	 */
	boolean changeWaiting(String eventKeyStart, String recipient, Function<Language, Map<String, String>> values);

	/** Sends waiting messages for every institute. Called by the scheduled job. */
	void sendWaiting();

	/** Messages of the current institute, newest first. The mobile number may be only a part of one. */
	PageResponse<SmsMessageResponse> search(SmsStatus status, String mobile, Pageable pageable);

	/** What the current institute has used of its monthly limit. */
	SmsUsageResponse usage();
}
