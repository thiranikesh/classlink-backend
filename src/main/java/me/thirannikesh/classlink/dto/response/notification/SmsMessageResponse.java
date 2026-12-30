package me.thirannikesh.classlink.dto.response.notification;

import java.time.Instant;

import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.entity.notification.SmsStatus;

/** The text is null for a login code, which nobody else may see (SMS-8). The time is when it was sent, or saved. */
public record SmsMessageResponse(long id, SmsEventType type, String recipient, String text, SmsStatus status,
		Instant time, String failureReason) {
}
