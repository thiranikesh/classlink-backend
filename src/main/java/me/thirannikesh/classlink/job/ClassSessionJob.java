package me.thirannikesh.classlink.job;

import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.classes.TimetableService;

/** Runs soon after the start as well, so a server that was off overnight catches up (CLS-6). */
@Component
@RequiredArgsConstructor
public class ClassSessionJob {

	private final TimetableService timetable;

	@Scheduled(initialDelay = 1, fixedDelay = 360, timeUnit = TimeUnit.MINUTES)
	void createMissingSessions() {
		timetable.createMissingSessions();
	}
}
