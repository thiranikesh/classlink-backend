package me.thirannikesh.classlink.service.impl.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import me.thirannikesh.classlink.common.Usernames;
import me.thirannikesh.classlink.dto.request.account.LoginRequest;
import me.thirannikesh.classlink.dto.response.account.LoginResponse;
import me.thirannikesh.classlink.dto.response.account.UserResponse;
import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.LoginAccount;
import me.thirannikesh.classlink.entity.account.RefreshToken;
import me.thirannikesh.classlink.entity.institute.Institute;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.exception.InvalidCredentialsException;
import me.thirannikesh.classlink.exception.InvalidTokenException;
import me.thirannikesh.classlink.repository.account.PlatformAdminRepository;
import me.thirannikesh.classlink.repository.account.RefreshTokenRepository;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.security.AccessTokenService;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.security.JwtProperties;
import me.thirannikesh.classlink.service.account.AuthService;
import me.thirannikesh.classlink.tenant.TenantContext;

/**
 * Uses TransactionTemplate because the institute must be set before the transaction opens,
 * and because a failed attempt must be saved even though login then reports an error.
 */
@Service
public class AuthServiceImpl implements AuthService {

	static final int MAX_FAILED_ATTEMPTS = 5;
	static final Duration LOCK_TIME = Duration.ofMinutes(15);
	/** Two browser tabs may refresh at the same moment with the same token. */
	static final Duration REUSE_GRACE = Duration.ofSeconds(10);

	private final InstituteRepository institutes;
	private final UserAccountRepository users;
	private final PlatformAdminRepository admins;
	private final RefreshTokenRepository refreshTokens;
	private final AccessTokenService accessTokens;
	private final PasswordEncoder passwords;
	private final TransactionTemplate transaction;
	private final Duration refreshLifetime;
	private final SecureRandom random = new SecureRandom();
	private final String unusedHash;

	public AuthServiceImpl(InstituteRepository institutes, UserAccountRepository users,
			PlatformAdminRepository admins, RefreshTokenRepository refreshTokens, AccessTokenService accessTokens,
			PasswordEncoder passwords, TransactionTemplate transaction, JwtProperties properties) {
		this.institutes = institutes;
		this.users = users;
		this.admins = admins;
		this.refreshTokens = refreshTokens;
		this.accessTokens = accessTokens;
		this.passwords = passwords;
		this.transaction = transaction;
		this.refreshLifetime = Duration.ofDays(properties.refreshTokenDays());
		this.unusedHash = passwords.encode(UUID.randomUUID().toString());
	}

	@Override
	public LoginResult login(LoginRequest request) {
		String username = Usernames.normalise(request.username());
		if (request.instituteCode() == null || request.instituteCode().isBlank()) {
			return attemptLogin(() -> admins.findForLogin(username), request.password(), null);
		}
		String code = request.instituteCode().trim().toLowerCase(Locale.ROOT);
		Institute institute = institutes.findByCode(code)
				.filter(found -> found.getStatus() == InstituteStatus.ACTIVE)
				.orElse(null);
		if (institute == null) {
			passwords.matches(request.password(), unusedHash);
			throw new InvalidCredentialsException();
		}
		return TenantContext.callAs(institute.getId(),
				() -> attemptLogin(() -> users.findForLogin(username), request.password(), institute));
	}

	private interface AccountFinder {
		Optional<? extends LoginAccount> find();
	}

	private record Attempt(LoginResult result, InvalidCredentialsException failure) {
	}

	private LoginResult attemptLogin(AccountFinder finder, String password, Institute institute) {
		Attempt attempt = transaction.execute(status -> {
			LoginAccount account = finder.find().orElse(null);
			if (account == null || account.getPasswordHash() == null
					|| account.getStatus() != AccountStatus.ACTIVE) {
				// Takes as long as a real check, so timing does not reveal which accounts exist.
				passwords.matches(password, unusedHash);
				return new Attempt(null, new InvalidCredentialsException());
			}
			Instant now = Instant.now();
			if (account.getLockedUntil() != null && account.getLockedUntil().isAfter(now)) {
				return new Attempt(null, new InvalidCredentialsException("ACCOUNT_LOCKED",
						"Too many wrong passwords. Try again in 15 minutes"));
			}
			if (!passwords.matches(password, account.getPasswordHash())) {
				int failed = account.getFailedAttempts() + 1;
				boolean lock = failed >= MAX_FAILED_ATTEMPTS;
				account.setFailedAttempts(lock ? 0 : failed);
				account.setLockedUntil(lock ? now.plus(LOCK_TIME) : null);
				return new Attempt(null, new InvalidCredentialsException());
			}
			account.setFailedAttempts(0);
			account.setLockedUntil(null);
			return new Attempt(issue(account, institute, UUID.randomUUID().toString(), now), null);
		});
		if (attempt.failure() != null) {
			throw attempt.failure();
		}
		return attempt.result();
	}

	@Override
	public LoginResult refresh(String refreshToken) {
		String tokenHash = hash(refreshToken);
		// The institute must be known before the transaction opens, so it is looked up first.
		RefreshToken known = refreshTokens.findByTokenHash(tokenHash).orElseThrow(InvalidTokenException::new);
		return known.getInstituteId() == null ? rotate(tokenHash)
				: TenantContext.callAs(known.getInstituteId(), () -> rotate(tokenHash));
	}

	private LoginResult rotate(String tokenHash) {
		LoginResult result = transaction.execute(status -> {
			Instant now = Instant.now();
			RefreshToken token = refreshTokens.findForUse(tokenHash).orElse(null);
			if (token == null || token.getRevokedAt() != null || token.getExpiresAt().isBefore(now)) {
				return null;
			}
			if (token.getUsedAt() != null && token.getUsedAt().plus(REUSE_GRACE).isBefore(now)) {
				// An old token came back, so it may have been stolen. End the whole login.
				refreshTokens.revokeLoginGroup(token.getLoginGroup(), now);
				return null;
			}
			long accountId = token.getUserId() != null ? token.getUserId() : token.getPlatformAdminId();
			LoginAccount account = accessTokens.findActive(accountId, token.getInstituteId()).orElse(null);
			if (account == null) {
				return null;
			}
			if (token.getUsedAt() == null) {
				token.setUsedAt(now);
			}
			Institute institute = token.getInstituteId() == null ? null
					: institutes.findById(token.getInstituteId()).orElseThrow();
			return issue(account, institute, token.getLoginGroup(), now);
		});
		if (result == null) {
			throw new InvalidTokenException();
		}
		return result;
	}

	@Override
	public void logout(String refreshToken) {
		transaction.executeWithoutResult(status -> refreshTokens.findForUse(hash(refreshToken))
				.ifPresent(token -> refreshTokens.revokeLoginGroup(token.getLoginGroup(), Instant.now())));
	}

	@Override
	public UserResponse currentUser(CurrentUser user) {
		LoginAccount account = accessTokens.findActive(user.id(), user.instituteId())
				.orElseThrow(InvalidTokenException::new);
		Institute institute = user.instituteId() == null ? null
				: institutes.findById(user.instituteId()).orElseThrow();
		return toResponse(account, institute);
	}

	private LoginResult issue(LoginAccount account, Institute institute, String loginGroup, Instant now) {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

		RefreshToken token = new RefreshToken();
		token.setInstituteId(account.getInstituteId());
		if (account.getInstituteId() == null) {
			token.setPlatformAdminId(account.getId());
		} else {
			token.setUserId(account.getId());
		}
		token.setLoginGroup(loginGroup);
		token.setTokenHash(hash(value));
		token.setExpiresAt(now.plus(refreshLifetime));
		refreshTokens.save(token);
		return new LoginResult(new LoginResponse(accessTokens.create(account), toResponse(account, institute)), value);
	}

	private static UserResponse toResponse(LoginAccount account, Institute institute) {
		return new UserResponse(account.getId(), account.getFullName(), account.getRole(), account.getLanguage(),
				institute == null ? null : institute.getCode(), institute == null ? null : institute.getName());
	}

	private static String hash(String token) {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}
}
