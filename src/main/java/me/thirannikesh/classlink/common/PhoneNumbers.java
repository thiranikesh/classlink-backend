package me.thirannikesh.classlink.common;

import java.util.regex.Pattern;

import me.thirannikesh.classlink.exception.BusinessRuleException;

/** Sri Lankan phone numbers, stored in international format (SMS-11). */
public final class PhoneNumbers {

	private static final Pattern MOBILE = Pattern.compile("\\+947\\d{8}");
	private static final Pattern ANY = Pattern.compile("\\+94[1-9]\\d{8}");

	private PhoneNumbers() {
	}

	/** Accepts forms such as 077 123 4567, 94771234567 and +94771234567. */
	public static String mobile(String input) {
		return check(input, MOBILE, "INVALID_MOBILE", "Enter a Sri Lankan mobile number, such as 077 123 4567");
	}

	/** Accepts land lines as well as mobiles. */
	public static String phone(String input) {
		return check(input, ANY, "INVALID_PHONE", "Enter a Sri Lankan phone number, such as 011 234 5678");
	}

	/** A stored number as people dial it, such as 0112345678. */
	public static String local(String number) {
		return number.startsWith("+94") ? "0" + number.substring(3) : number;
	}

	/** True when the text could be a mobile number, used to recognise parents' usernames. */
	public static boolean isMobile(String input) {
		return MOBILE.matcher(normalise(input)).matches();
	}

	private static String check(String input, Pattern pattern, String code, String message) {
		String number = normalise(input);
		if (!pattern.matcher(number).matches()) {
			throw new BusinessRuleException(code, message);
		}
		return number;
	}

	private static String normalise(String input) {
		String digits = input.replaceAll("[\\s()-]", "");
		if (digits.startsWith("0")) {
			return "+94" + digits.substring(1);
		}
		return digits.startsWith("94") ? "+" + digits : digits;
	}
}
