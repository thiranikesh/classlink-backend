package me.thirannikesh.classlink.service.impl.account;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.entity.account.CodePurpose;
import me.thirannikesh.classlink.entity.account.OneTimeCode;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.LimitReachedException;
import me.thirannikesh.classlink.repository.account.OneTimeCodeRepository;
import me.thirannikesh.classlink.service.account.OneTimeCodeService;

@Service
@RequiredArgsConstructor
public class OneTimeCodeServiceImpl implements OneTimeCodeService {

	private static final Duration LIFETIME = Duration.ofMinutes(10);
	private static final int MAX_ATTEMPTS = 5;
	private static final Duration WAIT_BETWEEN = Duration.ofMinutes(1);
	private static final int MAX_PER_HOUR = 5;

	private final OneTimeCodeRepository codes;
	private final PasswordEncoder encoder;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	@Override
	@Transactional
	public String create(CodePurpose purpose, String mobile, Long instituteId, Long userId) {
		Instant now = clock.instant();
		List<OneTimeCode> recent = codes.findRecent(mobile, purpose, userId, now.minus(Duration.ofHours(1)),
				Limit.of(MAX_PER_HOUR));
		if (recent.size() >= MAX_PER_HOUR) {
			throw new LimitReachedException("CODE_LIMIT", "Too many codes were requested. Try again in an hour",
					Duration.ofHours(1));
		}
		if (!recent.isEmpty() && recent.get(0).getCreatedAt().isAfter(now.minus(WAIT_BETWEEN))) {
			throw new LimitReachedException("CODE_LIMIT", "Wait a minute before asking for another code",
					WAIT_BETWEEN);
		}
		String value = "%06d".formatted(random.nextInt(1_000_000));
		OneTimeCode code = new OneTimeCode();
		code.setPurpose(purpose);
		code.setMobile(mobile);
		code.setInstituteId(instituteId);
		code.setUserId(userId);
		code.setCodeHash(encoder.encode(value));
		code.setExpiresAt(now.plus(LIFETIME));
		codes.save(code);
		return value;
	}

	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = BusinessRuleException.class)
	public void use(CodePurpose purpose, String mobile, Long userId, String value) {
		Instant now = clock.instant();
		OneTimeCode code = codes.findRecent(mobile, purpose, userId, now.minus(LIFETIME), Limit.of(1)).stream()
				.filter(found -> found.getUsedAt() == null && found.getExpiresAt().isAfter(now))
				.filter(found -> found.getAttempts() < MAX_ATTEMPTS)
				.findFirst()
				.orElseThrow(OneTimeCodeServiceImpl::invalid);
		code.setAttempts(code.getAttempts() + 1);
		if (!encoder.matches(value, code.getCodeHash())) {
			throw invalid();
		}
		code.setUsedAt(now);
	}

	static BusinessRuleException invalid() {
		return new BusinessRuleException("INVALID_CODE", "The code is wrong or has expired");
	}
}
