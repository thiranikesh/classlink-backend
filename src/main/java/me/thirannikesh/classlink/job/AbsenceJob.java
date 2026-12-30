package me.thirannikesh.classlink.job;

import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.attendance.AbsenceService;

/** Marks students who did not come (ATT-7). */
@Component
@RequiredArgsConstructor
public class AbsenceJob {

	private final AbsenceService absences;

	@Scheduled(initialDelay = 1, fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
	void markAbsences() {
		absences.markAbsences();
	}
}
