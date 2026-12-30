package me.thirannikesh.classlink.service.impl.classes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import me.thirannikesh.classlink.entity.account.Language;

/** Days, dates and times as they are written in SMS. */
public final class ClassTexts {

	private static final List<String> ENGLISH_DAYS = List.of("Monday", "Tuesday", "Wednesday", "Thursday", "Friday",
			"Saturday", "Sunday");
	private static final List<String> SINHALA_DAYS = List.of("සඳුදා", "අඟහරුවාදා", "බදාදා", "බ්‍රහස්පතින්දා", "සිකුරාදා",
			"සෙනසුරාදා", "ඉරිදා");
	private static final List<String> SINHALA_MONTHS = List.of("ජනවාරි", "පෙබරවාරි", "මාර්තු", "අප්‍රේල්", "මැයි", "ජූනි", "ජූලි",
			"අගෝස්තු", "සැප්තැම්බර්", "ඔක්තෝබර්", "නොවැම්බර්", "දෙසැම්බර්");
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h.mm a", Locale.ENGLISH);
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

	private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH);

	private ClassTexts() {
	}

	static String day(int dayOfWeek, Language language) {
		return (language == Language.SI ? SINHALA_DAYS : ENGLISH_DAYS).get(dayOfWeek - 1);
	}

	/** Tue 29 Dec, or 2026-12-29 with the day in Sinhala. */
	public static String date(LocalDate date, Language language) {
		return language == Language.SI ? date + " " + day(date.getDayOfWeek().getValue(), language) : DATE.format(date);
	}

	/** The name of the month, such as December. */
	public static String month(LocalDate date, Language language) {
		return language == Language.SI ? SINHALA_MONTHS.get(date.getMonthValue() - 1) : MONTH.format(date);
	}

	public static String time(LocalTime time) {
		return TIME.format(time);
	}
}
