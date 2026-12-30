package me.thirannikesh.classlink.common;

import java.util.Locale;

/** Staff log in with an email, students with a student ID and parents with a mobile number (ACC-1). */
public final class Usernames {

	private Usernames() {
	}

	/** Gives the stored form, so 077 123 4567 and +94771234567 are the same username. */
	public static String normalise(String input) {
		return PhoneNumbers.isMobile(input) ? PhoneNumbers.mobile(input) : input.trim().toLowerCase(Locale.ROOT);
	}
}
