package me.thirannikesh.classlink.job;

import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.fee.FeeReminderService;

/** Tells parents about late fees. */
@Component
@RequiredArgsConstructor
public class FeeReminderJob {

	private final FeeReminderService reminders;

	@Scheduled(initialDelay = 2, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
	void remindParents() {
		reminders.remindParents();
	}
}
