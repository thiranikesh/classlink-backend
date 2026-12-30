package me.thirannikesh.classlink.common;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

/** Dates and class times are those of Sri Lanka, whatever the server's own time zone is. */
public final class LocalDates {

	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

	private LocalDates() {
	}

	/** The day in Sri Lanka at this moment. */
	public static LocalDate of(Instant instant) {
		return LocalDate.ofInstant(instant, ZONE);
	}

	/** The moment of a local time in Sri Lanka. */
	public static Instant instant(LocalDateTime time) {
		return time.atZone(ZONE).toInstant();
	}

	public static LocalDate today(Clock clock) {
		return LocalDate.now(clock.withZone(ZONE));
	}

	/** Class dates are created up to this day, the end of next month (CLS-6). */
	public static LocalDate lastSessionDay(Clock clock) {
		return YearMonth.from(today(clock)).plusMonths(1).atEndOfMonth();
	}

	public static LocalDateTime now(Clock clock) {
		return LocalDateTime.now(clock.withZone(ZONE));
	}
}
