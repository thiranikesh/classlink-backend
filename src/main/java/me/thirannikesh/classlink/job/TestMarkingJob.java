package me.thirannikesh.classlink.job;

import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.onlinetest.TestMarkingService;

@Component
@RequiredArgsConstructor
public class TestMarkingJob {

	private final TestMarkingService marking;

	@Scheduled(fixedDelay = 15, timeUnit = TimeUnit.SECONDS)
	void markClosedTests() {
		marking.markClosed();
	}
}
