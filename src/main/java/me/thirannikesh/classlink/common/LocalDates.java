package me.thirannikesh.classlink.common;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Dates and class times are those of Sri Lanka, whatever the server's own time zone is. */
public final class LocalDates {

	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

	private LocalDates() {
	}

	public static LocalDate today(Clock clock) {
		return LocalDate.now(clock.withZone(ZONE));
	}

	public static LocalDateTime now(Clock clock) {
		return LocalDateTime.now(clock.withZone(ZONE));
	}
}
