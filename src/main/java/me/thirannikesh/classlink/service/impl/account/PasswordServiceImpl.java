package me.thirannikesh.classlink.service.impl.account;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.Usernames;
import me.thirannikesh.classlink.dto.request.account.PasswordCodeRequest;
import me.thirannikesh.classlink.dto.request.account.SetPasswordRequest;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.CodePurpose;
import me.thirannikesh.classlink.entity.account.UserAccount;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.entity.notification.SmsEventType;
import me.thirannikesh.classlink.exception.BusinessRuleException;
import me.thirannikesh.classlink.exception.LimitReachedException;
import me.thirannikesh.classlink.repository.account.RefreshTokenRepository;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.service.account.OneTimeCodeService;
import me.thirannikesh.classlink.service.account.PasswordService;
import me.thirannikesh.classlink.service.notification.SmsService;
import me.thirannikesh.classlink.tenant.TenantContext;

@Service
@RequiredArgsConstructor
public class PasswordServiceImpl implements PasswordService {

	/** The longest password that BCrypt can use. Sinhala letters take three bytes each. */
	private static final int MAX_PASSWORD_BYTES = 72;

	private final InstituteRepository institutes;
	private final UserAccountRepository users;
	private final RefreshTokenRepository refreshTokens;
	private final OneTimeCodeService codes;
	private final SmsService sms;
	private final PasswordEncoder passwords;
	private final TransactionTemplate transaction;
	private final Clock clock;

	@Override
	public void requestCode(PasswordCodeRequest request) {
		activeInstitute(request.instituteCode()).ifPresent(institute -> TenantContext.runAs(institute.getId(), () -> {
			try {
				transaction.executeWithoutResult(status -> activeUser(request.username())
						.filter(user -> user.getMobile() != null)
						.ifPresent(user -> sendCode(institute, user)));
			} catch (LimitReachedException ex) {
				// Reporting this would reveal that the account exists.
			}
		}));
	}

	private void sendCode(Institute institute, UserAccount user) {
		String code = codes.create(CodePurpose.SET_PASSWORD, user.getMobile(), institute.getId(), user.getId());
		sms.queue(SmsEventType.ACCOUNT_CODE, "code:" + UUID.randomUUID(), user.getMobile(), user.getId(),
				user.getLanguage(), Map.of("institute", institute.getName(), "code", code));
	}

	@Override
	public void setPassword(SetPasswordRequest request) {
		if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new BusinessRuleException("PASSWORD_TOO_LONG", "Choose a shorter password");
		}
		Institute institute = activeInstitute(request.instituteCode())
				.orElseThrow(OneTimeCodeServiceImpl::invalid);
		TenantContext.runAs(institute.getId(), () -> {
			UserAccount found = activeUser(request.username())
					.filter(user -> user.getMobile() != null)
					.orElseThrow(OneTimeCodeServiceImpl::invalid);
			codes.use(CodePurpose.SET_PASSWORD, found.getMobile(), found.getId(), request.code());
			transaction.executeWithoutResult(status -> {
				UserAccount user = users.findById(found.getId()).orElseThrow();
				user.setPasswordHash(passwords.encode(request.newPassword()));
				user.setTokenVersion(user.getTokenVersion() + 1);
				user.setFailedAttempts(0);
				user.setLockedUntil(null);
				refreshTokens.revokeAllForUser(institute.getId(), user.getId(), clock.instant());
			});
		});
	}

	private Optional<Institute> activeInstitute(String code) {
		return institutes.findByCode(code.trim().toLowerCase(Locale.ROOT))
				.filter(institute -> institute.getStatus() == InstituteStatus.ACTIVE);
	}

	private Optional<UserAccount> activeUser(String username) {
		return users.findByUsername(Usernames.normalise(username))
				.filter(user -> user.getStatus() == AccountStatus.ACTIVE);
	}
}
