package me.thirannikesh.classlink.controller.account;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.dto.request.account.LoginRequest;
import me.thirannikesh.classlink.dto.request.account.PasswordCodeRequest;
import me.thirannikesh.classlink.dto.request.account.SetPasswordRequest;
import me.thirannikesh.classlink.dto.response.account.LoginResponse;
import me.thirannikesh.classlink.dto.response.account.UserResponse;
import me.thirannikesh.classlink.exception.InvalidTokenException;
import me.thirannikesh.classlink.security.CorsProperties;
import me.thirannikesh.classlink.security.CurrentUser;
import me.thirannikesh.classlink.security.JwtProperties;
import me.thirannikesh.classlink.service.account.AuthService;
import me.thirannikesh.classlink.service.account.AuthService.LoginResult;
import me.thirannikesh.classlink.service.account.PasswordService;

@RestController
@RequestMapping(AuthController.PATH)
@RequiredArgsConstructor
public class AuthController {

	static final String PATH = "/api/v1/auth";
	static final String REFRESH_COOKIE = "classlink_refresh";

	private final AuthService authService;
	private final PasswordService passwordService;
	private final JwtProperties jwtProperties;
	private final CorsProperties corsProperties;
	private final InstituteAddresses addresses;

	@PostMapping("/login")
	ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
		return withCookie(authService.login(request));
	}

	@PostMapping("/refresh")
	ResponseEntity<LoginResponse> refresh(
			@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
			@RequestHeader(name = HttpHeaders.ORIGIN, required = false) String origin) {
		requireKnownOrigin(origin);
		if (refreshToken == null) {
			throw new InvalidTokenException();
		}
		return withCookie(authService.refresh(refreshToken));
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(
			@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
			@RequestHeader(name = HttpHeaders.ORIGIN, required = false) String origin) {
		requireKnownOrigin(origin);
		if (refreshToken != null) {
			authService.logout(refreshToken);
		}
		return ResponseEntity.noContent()
				.header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO))
				.build();
	}

	/** Gives the same answer whether or not the account exists. */
	@PostMapping("/codes")
	ResponseEntity<Void> requestCode(@Valid @RequestBody PasswordCodeRequest request) {
		passwordService.requestCode(request);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/password")
	ResponseEntity<Void> setPassword(@Valid @RequestBody SetPasswordRequest request) {
		passwordService.setPassword(request);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/me")
	UserResponse me(@AuthenticationPrincipal CurrentUser user) {
		return authService.currentUser(user);
	}

	/** The browser adds the cookie by itself, so another site must not be able to use these endpoints. */
	private void requireKnownOrigin(String origin) {
		if (origin == null
				|| !corsProperties.allowedOrigins().contains(origin) && !addresses.isInstituteOrigin(origin)) {
			throw new AccessDeniedException("Unknown origin");
		}
	}

	private ResponseEntity<LoginResponse> withCookie(LoginResult result) {
		return ResponseEntity.ok()
				.header(HttpHeaders.SET_COOKIE,
						cookie(result.refreshToken(), Duration.ofDays(jwtProperties.refreshTokenDays())))
				.header(HttpHeaders.CACHE_CONTROL, "no-store")
				.body(result.response());
	}

	private String cookie(String value, Duration maxAge) {
		return ResponseCookie.from(REFRESH_COOKIE, value)
				.httpOnly(true)
				.secure(jwtProperties.refreshCookieSecure())
				.sameSite("Strict")
				.path(PATH)
				.maxAge(maxAge)
				.build()
				.toString();
	}
}
