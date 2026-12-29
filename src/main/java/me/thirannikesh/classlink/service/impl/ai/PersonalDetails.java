package me.thirannikesh.classlink.service.impl.ai;

import java.util.Arrays;
import java.util.regex.Pattern;

/** Takes out what can be recognised as personal before a question leaves the system. It cannot find everything. */
final class PersonalDetails {

	private static final String REMOVED = "[...]";
	/** Nine digits after 0 or 94, in groups of any usual size. Lists of single numbers are left alone. */
	private static final Pattern PHONE = Pattern.compile(
			"(?<!\\d)(?:\\+?94[\\s-]?|0)(?=\\d(?:[\\s-]?\\d){8}(?!\\d))\\d{2,3}(?:[\\s-]?\\d{2,4}){2,4}(?!\\d)");
	private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
	/** Shorter parts of a name are too often ordinary words. */
	private static final int SHORTEST_NAME = 4;

	private PersonalDetails() {
	}

	static String remove(String text, String ownName, String studentNo) {
		String result = EMAIL.matcher(text).replaceAll(REMOVED);
		result = PHONE.matcher(result).replaceAll(REMOVED);
		result = removeWord(result, studentNo);
		for (String part : Arrays.stream(ownName.trim().split("[\\s.,'’-]+")).filter(name -> name.length() >= SHORTEST_NAME)
				.toList()) {
			result = removeWord(result, part);
		}
		return result;
	}

	private static String removeWord(String text, String word) {
		return Pattern.compile("(?<![\\p{L}\\p{M}\\d])" + Pattern.quote(word) + "(?![\\p{L}\\p{M}\\d])",
				Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text).replaceAll(REMOVED);
	}
}
