package me.thirannikesh.classlink.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import me.thirannikesh.classlink.exception.LimitReachedException;

/**
 * Limits how often one address can call the endpoints that need no login (NFR-5).
 * The counts are kept in memory, which is enough for a single server.
 */
public class PublicRateLimitFilter extends OncePerRequestFilter {

	/** The login page loads these by itself, so they are counted apart from people's own tries. */
	public static final String PUBLIC_PAGES = "/api/v1/public/";
	private static final int PAGES_FOR_EACH_TRY = 5;

	private final int perMinute;
	private final Clock clock;
	private final HandlerExceptionResolver errors;
	private final Map<String, Integer> counts = new ConcurrentHashMap<>();
	private final AtomicLong currentMinute = new AtomicLong();

	public PublicRateLimitFilter(int perMinute, Clock clock, HandlerExceptionResolver errors) {
		this.perMinute = perMinute;
		this.clock = clock;
		this.errors = errors;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getServletPath();
		// Refresh is left out: it needs a valid cookie, and people at one institute share an address.
		return !isPublicPage(request) && (!"POST".equals(request.getMethod())
				|| !(path.startsWith("/api/v1/institute-applications") || path.equals("/api/v1/auth/login")
						|| path.equals("/api/v1/auth/codes") || path.equals("/api/v1/auth/password")));
	}

	private static boolean isPublicPage(HttpServletRequest request) {
		return request.getServletPath().startsWith(PUBLIC_PAGES);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		long minute = clock.millis() / 60_000;
		if (currentMinute.getAndSet(minute) != minute) {
			counts.clear();
		}
		boolean isPage = isPublicPage(request);
		int allowed = isPage ? perMinute * PAGES_FOR_EACH_TRY : perMinute;
		if (counts.merge((isPage ? "page " : "try ") + request.getRemoteAddr(), 1, Integer::sum) > allowed) {
			errors.resolveException(request, response, null, new LimitReachedException("TOO_MANY_REQUESTS",
					"Too many tries. Wait a minute and try again", Duration.ofMinutes(1)));
			return;
		}
		chain.doFilter(request, response);
	}
}
