package me.thirannikesh.classlink.job;

import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.service.fee.FeeChargingService;

/** Runs every hour, so a new month is charged soon after it begins, or when the server is back (FEE-1). */
@Component
@RequiredArgsConstructor
public class MonthlyFeeJob {

	private final FeeChargingService charging;

	@Scheduled(initialDelay = 1, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
	void createMissingFees() {
		charging.chargeMissing();
	}
}
