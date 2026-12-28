package me.thirannikesh.classlink.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import me.thirannikesh.classlink.entity.account.AccountStatus;
import me.thirannikesh.classlink.entity.account.LoginAccount;
import me.thirannikesh.classlink.entity.account.Role;
import me.thirannikesh.classlink.entity.institute.InstituteStatus;
import me.thirannikesh.classlink.exception.InvalidTokenException;
import me.thirannikesh.classlink.repository.account.PlatformAdminRepository;
import me.thirannikesh.classlink.repository.account.UserAccountRepository;
import me.thirannikesh.classlink.repository.institute.InstituteRepository;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Creates access tokens and checks them on each request. */
@Service
public class AccessTokenService {

	private static final String INSTITUTE = "inst";
	private static final String ROLE = "role";
	private static final String TOKEN_VERSION = "ver";

	private final JwtEncoder encoder;
	private final JwtDecoder decoder;
	private final Duration lifetime;
	private final InstituteRepository institutes;
	private final UserAccountRepository users;
	private final PlatformAdminRepository admins;

	public AccessTokenService(JwtProperties properties, InstituteRepository institutes,
			UserAccountRepository users, PlatformAdminRepository admins) {
		SecretKey key = new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		this.lifetime = Duration.ofMinutes(properties.accessTokenMinutes());
		this.institutes = institutes;
		this.users = users;
		this.admins = admins;
	}

	public String create(LoginAccount account) {
		Instant now = Instant.now();
		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
				.subject(String.valueOf(account.getId()))
				.issuedAt(now)
				.expiresAt(now.plus(lifetime))
				.claim(ROLE, account.getRole().name())
				.claim(TOKEN_VERSION, account.getTokenVersion());
		if (account.getInstituteId() != null) {
			claims.claim(INSTITUTE, account.getInstituteId());
		}
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
	}

	/** Checks the token, and that the account and institute are still active (ACC-6). */
	public CurrentUser authenticate(String token) {
		Jwt jwt;
		try {
			jwt = decoder.decode(token);
		} catch (JwtException ex) {
			throw new InvalidTokenException();
		}
		long accountId = Long.parseLong(jwt.getSubject());
		Long instituteId = jwt.getClaim(INSTITUTE);
		Number tokenVersion = jwt.getClaim(TOKEN_VERSION);

		LoginAccount account = findActive(accountId, instituteId)
				.filter(found -> found.getTokenVersion() == tokenVersion.intValue())
				.filter(found -> found.getRole() == Role.valueOf(jwt.getClaimAsString(ROLE)))
				.orElseThrow(InvalidTokenException::new);
		return new CurrentUser(account.getId(), account.getInstituteId(), account.getRole(), account.getFullName());
	}

	/** Finds an active account whose institute, if it has one, is active too. */
	public Optional<LoginAccount> findActive(long accountId, Long instituteId) {
		Optional<? extends LoginAccount> account;
		if (instituteId == null) {
			account = admins.findById(accountId);
		} else {
			boolean instituteActive = institutes.findById(instituteId)
					.filter(institute -> institute.getStatus() == InstituteStatus.ACTIVE)
					.isPresent();
			account = instituteActive
					? TenantContext.callAs(instituteId, () -> users.findById(accountId))
					: Optional.empty();
		}
		return account.map(LoginAccount.class::cast)
				.filter(found -> found.getStatus() == AccountStatus.ACTIVE);
	}
}
