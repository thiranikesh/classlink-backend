package me.thirannikesh.classlink.integration.sms;

public interface SmsProvider {

	enum Outcome {
		SENT,
		/** Definitely not sent, so it is safe to try again. */
		REFUSED,
		/** For example a timeout. It may have been sent. */
		UNCLEAR
	}

	record Result(Outcome outcome, String reference, String reason) {
	}

	Result send(String recipient, String text);

	/** True when messages never reach a phone, so there is no need to wait for daytime. */
	default boolean isTestOnly() {
		return false;
	}
}
