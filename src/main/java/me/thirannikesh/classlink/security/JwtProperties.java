package me.thirannikesh.classlink.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Validated
@ConfigurationProperties("classlink.jwt")
public record JwtProperties(
		@NotNull @Size(min = 32, message = "JWT_SECRET must have at least 32 characters") String secret,
		@Min(1) int accessTokenMinutes,
		@Min(1) int refreshTokenDays,
		boolean refreshCookieSecure) {
}
