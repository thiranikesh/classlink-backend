package me.thirannikesh.classlink.security;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import me.thirannikesh.classlink.exception.InvalidTokenException;
import me.thirannikesh.classlink.tenant.TenantContext;

/** Reads the access token and sets the user and institute for the rest of the request. */
public class AccessTokenFilter extends OncePerRequestFilter {

	private static final String PREFIX = "Bearer ";

	private final AccessTokenService accessTokens;
	private final HandlerExceptionResolver errors;

	public AccessTokenFilter(AccessTokenService accessTokens, HandlerExceptionResolver errors) {
		this.accessTokens = accessTokens;
		this.errors = errors;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null || !header.startsWith(PREFIX)) {
			chain.doFilter(request, response);
			return;
		}
		CurrentUser user;
		try {
			user = accessTokens.authenticate(header.substring(PREFIX.length()));
		} catch (InvalidTokenException ex) {
			errors.resolveException(request, response, null, ex);
			return;
		}
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null,
				List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()))));
		SecurityContextHolder.setContext(context);

		if (user.instituteId() == null) {
			chain.doFilter(request, response);
			return;
		}
		try (TenantContext.Scope scope = TenantContext.open(user.instituteId())) {
			chain.doFilter(request, response);
		}
	}
}
