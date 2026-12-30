package me.thirannikesh.classlink.config;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.DispatcherType;
import me.thirannikesh.classlink.common.InstituteAddresses;
import me.thirannikesh.classlink.security.AccessTokenFilter;
import me.thirannikesh.classlink.security.AccessTokenService;
import me.thirannikesh.classlink.security.CorsProperties;
import me.thirannikesh.classlink.security.JwtProperties;
import me.thirannikesh.classlink.security.PublicRateLimitFilter;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({ JwtProperties.class, CorsProperties.class })
public class SecurityConfig {

	private static final String[] INSTITUTE_ROLES = { "OWNER", "OFFICE", "TEACHER", "STUDENT", "PARENT" };

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AccessTokenService accessTokens,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors, Clock clock,
			@Value("${classlink.rate-limit.public-per-minute}") int publicPerMinute) throws Exception {
		return http
				// Calls use the Authorization header, which other sites cannot add. The two endpoints
				// that use a cookie are protected by SameSite and an Origin check in AuthController.
				.csrf(AbstractHttpConfigurer::disable)
				.cors(Customizer.withDefaults())
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(requests -> requests
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/refresh",
								"/api/v1/auth/logout", "/api/v1/auth/codes", "/api/v1/auth/password",
								"/api/v1/institute-applications", "/api/v1/institute-applications/codes")
						.permitAll()
						.requestMatchers(HttpMethod.GET, PublicRateLimitFilter.PUBLIC_PAGES + "**").permitAll()
						.requestMatchers("/api/v1/auth/me").authenticated()
						.requestMatchers("/api/v1/platform/**").hasRole("PLATFORM_ADMIN")
						.requestMatchers("/api/v1/**").hasAnyRole(INSTITUTE_ROLES)
						.anyRequest().denyAll())
				.exceptionHandling(handling -> handling
						.authenticationEntryPoint((request, response, ex) ->
								errors.resolveException(request, response, null, ex))
						.accessDeniedHandler((request, response, ex) ->
								errors.resolveException(request, response, null, ex)))
				.addFilterBefore(new PublicRateLimitFilter(publicPerMinute, clock, errors), AuthorizationFilter.class)
				.addFilterBefore(new AccessTokenFilter(accessTokens, errors), AuthorizationFilter.class)
				.build();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(CorsProperties properties, InstituteAddresses addresses) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(properties.allowedOrigins());
		cors.setAllowedOriginPatterns(List.of(addresses.originPattern()));
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept-Language", "Idempotency-Key"));
		cors.setExposedHeaders(List.of("Content-Disposition", "Retry-After"));
		cors.setAllowCredentials(true);
		cors.setMaxAge(Duration.ofHours(1));
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", cors);
		return source;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
