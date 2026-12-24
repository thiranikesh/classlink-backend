package me.thirannikesh.classlink.entity.notification;

public enum SmsStatus {
	QUEUED,
	SENDING,
	SENT,
	/** Refused by the provider after every retry. */
	FAILED,
	/** The provider may or may not have sent it, so it is never sent again automatically. */
	UNCONFIRMED,
	NOT_SENT_LIMIT
}
