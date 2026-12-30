package me.thirannikesh.classlink.service.notification;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fills in message templates and counts how many SMS parts a text uses. */
public final class SmsText {

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
	private static final String BASIC = "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?"
			+ "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà";
	private static final String EXTENDED = "^{}\\[~]|€\f";

	private SmsText() {
	}

	public static String fill(String template, Map<String, String> values) {
		return PLACEHOLDER.matcher(template).replaceAll(match -> {
			String value = values.get(match.group(1));
			if (value == null) {
				throw new IllegalArgumentException("No value for {" + match.group(1) + "}");
			}
			return Matcher.quoteReplacement(value);
		});
	}

	/** 160 characters fit in one message, or 70 when any character is outside the basic SMS alphabet. */
	public static int parts(String text) {
		int length = 0;
		for (char character : text.toCharArray()) {
			if (BASIC.indexOf(character) >= 0) {
				length++;
			} else if (EXTENDED.indexOf(character) >= 0) {
				length += 2;
			} else {
				return parts(text.length(), 70, 67);
			}
		}
		return parts(length, 160, 153);
	}

	private static int parts(int length, int single, int multiple) {
		return length <= single ? 1 : (length + multiple - 1) / multiple;
	}
}
