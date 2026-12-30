package me.thirannikesh.classlink.service.impl.ai;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.entity.ai.AiFeature;
import me.thirannikesh.classlink.entity.ai.AiUsage;
import me.thirannikesh.classlink.exception.LimitReachedException;
import me.thirannikesh.classlink.repository.ai.AiUsageRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.ai.AiUsageService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class AiUsageServiceImpl implements AiUsageService {

	private static final ZoneId ZONE = ZoneId.of("Asia/Colombo");

	/** Safely longer than the provider waits for an answer. */
	private static final Duration LONGEST_REQUEST = Duration.ofMinutes(5);

	private final AiUsageRepository usages;
	private final InstituteRepository institutes;
	private final Clock clock;

	@Override
	@Transactional
	public long start(long userId, AiFeature feature) {
		// The lock comes first, so that requests at the same moment are counted one after the other.
		int limit = institutes.lockForChange(TenantContext.require()).orElseThrow().getAiLimit();
		ZonedDateTime now = clock.instant().atZone(ZONE);
		ZonedDateTime month = now.truncatedTo(ChronoUnit.DAYS).withDayOfMonth(1);
		if (usages.countSince(month.toInstant(), now.toInstant().minus(LONGEST_REQUEST)) >= limit) {
			throw new LimitReachedException("AI_LIMIT", "The institute has used its AI requests for this month",
					Duration.between(now, month.plusMonths(1)));
		}
		return usages.saveAndFlush(new AiUsage(userId, feature)).getId();
	}

	@Override
	@Transactional
	public void finish(long usageId, int tokensIn, int tokensOut) {
		AiUsage usage = usages.findById(usageId).orElseThrow();
		usage.setTokensIn(tokensIn);
		usage.setTokensOut(tokensOut);
		usage.setFinishedAt(clock.instant());
	}

	@Override
	@Transactional
	public void cancel(long usageId) {
		usages.deleteById(usageId);
	}
}
